mod advertise;
mod capture;
mod cli;
mod commands;
mod control;
mod ids;
mod pactl;
mod pairing;
mod pipesource;
mod registry;
mod relay;
mod sdp;
mod shutdown;
mod speakers;
mod uplink;
mod virtualsink;

use std::io;
use std::net::{Ipv4Addr, SocketAddr, TcpListener, UdpSocket};
use std::sync::Arc;
use std::thread;
use std::time::Duration;

use ausha_core::crypto::{self, Sealer};
use ausha_core::protocol::{Encryption, StreamParams};
use registry::Registry;

fn main() {
    match cli::parse() {
        Ok(cli::Invocation::Mute) => finish_command(commands::send("mute")),
        Ok(cli::Invocation::Unmute) => finish_command(commands::send("unmute")),
        Ok(cli::Invocation::Run(cli)) => run_sender(cli),
        Err(e) => {
            eprintln!("error: {e}\n\n{}", cli::USAGE);
            std::process::exit(2);
        }
    }
}

fn finish_command(result: io::Result<()>) {
    if let Err(e) = result {
        eprintln!("error: {e}");
        std::process::exit(1);
    }
}

fn run_sender(cli: cli::Cli) {
    shutdown::listen();
    let result = run(cli);
    // The uplink's PulseAudio module, the virtual sink and the speakers' mute
    // outlive this process, and the sessions that own them live on threads
    // whose destructors a signal will not run.
    pipesource::unload_all();
    virtualsink::remove();
    speakers::restore();
    commands::remove_socket();

    if let Err(e) = result {
        eprintln!("error: {e}");
        std::process::exit(1);
    }
}

/// What the uplink's capture device is called in everyone's input list.
const MICROPHONE_NAME: &str = "ausha_in";

fn run(cli: cli::Cli) -> io::Result<()> {
    let token = cli.token.clone().unwrap_or_else(ids::random_token);
    let ssrc = ids::random_ssrc();
    let stream = StreamParams::new(ssrc);
    let encryption = cli.encrypt.then(|| Encryption {
        cipher: crypto::CIPHER.to_string(),
        salt: ids::random_salt(),
    });
    let secret = encryption
        .as_ref()
        .map(|encryption| encryption.secret(&token))
        .transpose()
        .map_err(io::Error::other)?;
    let mut sealer = secret
        .as_ref()
        .map(|secret| Sealer::new(&secret.key(crypto::Direction::Downlink)));
    let registry = Arc::new(Registry::new());

    let media = Arc::new(UdpSocket::bind((Ipv4Addr::UNSPECIFIED, cli.media_port))?);
    let (ingest, rtcp) = bind_ingest_pair()?;
    ingest.set_read_timeout(Some(Duration::from_secs(1)))?;

    if let Some(target) = cli.static_client {
        registry.add_static_target(target);
        println!("media: static receiver {target}");
        if let Some(path) = &cli.sdp_out {
            std::fs::write(path, sdp::describe(target, &stream, cli.bitrate_kbps))?;
            println!("media: wrote {} for ffplay", path.display());
            if cli.encrypt {
                eprintln!("media: warning: ffplay cannot play an encrypted stream");
            }
        }
    }

    // Bound once for the run, so the capture device is in everyone's input
    // list whether or not a phone is connected right now.
    let microphone = match cli.uplink {
        true => Some(uplink::Listener::bind(cli.uplink_port, MICROPHONE_NAME)?),
        false => None,
    };

    let device = match cli.virtual_sink {
        true => Some(virtualsink::create()?),
        false => cli.capture.clone(),
    };
    let input = capture::source::resolve(device)?;
    // A virtual sink already plays nowhere, and muting it can silence the
    // monitor that is being streamed.
    let speakers = match cli.keep_speakers || cli.virtual_sink {
        true => None,
        false => speakers::Speakers::behind(&input.device),
    };

    let control = TcpListener::bind((Ipv4Addr::UNSPECIFIED, cli.control_port))?;
    let server = Arc::new(control::ControlServer {
        registry: registry.clone(),
        token: token.clone(),
        media_port: cli.media_port,
        stream: stream.clone(),
        encryption: encryption.clone(),
        secret,
        uplink: microphone,
        speakers,
    });
    thread::spawn({
        let server = server.clone();
        move || control::serve(control, server)
    });
    if let Err(e) = commands::listen(server) {
        eprintln!("commands: mute and unmute will not work ({e})");
    }
    thread::spawn({
        let media = media.clone();
        let registry = registry.clone();
        move || relay::listen_for_punch(media, registry)
    });

    let compat_ingest = start_compat(&cli.compat_ts)?;

    let mut ffmpeg = capture::spawn(&capture::Settings {
        input,
        bitrate_kbps: cli.bitrate_kbps,
        ssrc,
        ingest: ingest.local_addr()?,
        rtcp_port: rtcp.local_addr()?.port(),
        compat_ingest,
    })?;

    let _advertisement = if cli.no_discovery {
        None
    } else {
        advertise::Advertisement::publish(&cli.name, cli.control_port, cli.bitrate_kbps)
            .map_err(|e| eprintln!("discovery: not advertising ({e})"))
            .ok()
    };

    announce(&cli, &token, ssrc);
    pump(&ingest, &media, &registry, &mut ffmpeg, sealer.as_mut())
}

fn pump(
    ingest: &UdpSocket,
    media: &UdpSocket,
    registry: &Registry,
    encoder: &mut capture::Encoder,
    mut sealer: Option<&mut Sealer>,
) -> io::Result<()> {
    while !shutdown::requested() {
        relay::forward(ingest, media, registry, sealer.as_deref_mut())?;
        if let Some(status) = encoder.exit_status()? {
            return Err(io::Error::other(format!("ffmpeg exited: {status}")));
        }
    }
    println!("stopping");
    Ok(())
}

/// Spawns the MPEG-TS fan-out and returns the loopback address ffmpeg should
/// mux that stream to, or `None` when no compatibility target was requested.
fn start_compat(targets: &[SocketAddr]) -> io::Result<Option<SocketAddr>> {
    if targets.is_empty() {
        return Ok(None);
    }
    let ingest = UdpSocket::bind((Ipv4Addr::LOCALHOST, 0))?;
    ingest.set_read_timeout(Some(Duration::from_secs(1)))?;
    let address = ingest.local_addr()?;
    let sender = UdpSocket::bind((Ipv4Addr::UNSPECIFIED, 0))?;

    for target in targets {
        println!(
            "compat: MPEG-TS to {target} (mpv udp://0.0.0.0:{})",
            target.port()
        );
    }
    let targets = targets.to_vec();
    thread::spawn(move || relay::forward_compat(ingest, sender, targets));
    Ok(Some(address))
}

/// Binds an even RTP port and the odd RTCP port above it, as RTP convention
/// requires. The RTCP socket is never read; it exists so ffmpeg's reports do
/// not draw ICMP port-unreachable replies.
fn bind_ingest_pair() -> io::Result<(UdpSocket, UdpSocket)> {
    for port in (5004..5040).step_by(2) {
        let Ok(rtp) = UdpSocket::bind((Ipv4Addr::LOCALHOST, port)) else {
            continue;
        };
        if let Ok(rtcp) = UdpSocket::bind((Ipv4Addr::LOCALHOST, port + 1)) {
            return Ok((rtp, rtcp));
        }
    }
    Err(io::Error::other("no free loopback RTP port pair"))
}

fn announce(cli: &cli::Cli, token: &str, ssrc: u32) {
    println!("control: tcp/{}", cli.control_port);
    println!(
        "media:   udp/{} ssrc {ssrc:08x}{}",
        cli.media_port,
        if cli.encrypt {
            format!(", encrypted with {}", crypto::CIPHER)
        } else {
            String::new()
        }
    );
    if cli.uplink {
        println!(
            "uplink:  udp/{} — one receiver's microphone, as capture device \"{}\"",
            cli.uplink_port, MICROPHONE_NAME
        );
    }
    println!("pairing: {}", ids::format_token(token));

    let Some(address) = advertise::best_local_address() else {
        return;
    };
    let link = pairing::link(&address.to_string(), cli.control_port, token, &cli.name);
    println!("link:    {link}");
    if cli.no_qr {
        return;
    }
    if let Some(code) = pairing::qr(&link) {
        println!("\nScan this with the Ausha app to connect:\n\n{code}");
    }
}
