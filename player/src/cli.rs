//! Command line arguments.

use std::net::SocketAddr;
use std::path::PathBuf;

use ausha_core::config;

pub struct Cli {
    pub control_port: u16,
    pub media_port: u16,
    pub bitrate_kbps: u32,
    pub token: Option<String>,
    pub static_client: Option<SocketAddr>,
    pub sdp_out: Option<PathBuf>,
    pub compat_ts: Vec<SocketAddr>,
    pub name: String,
    pub capture: Option<String>,
    pub no_discovery: bool,
    pub no_qr: bool,
    pub encrypt: bool,
    pub uplink: bool,
    pub uplink_port: u16,
    pub keep_speakers: bool,
    pub virtual_sink: bool,
}

impl Default for Cli {
    fn default() -> Self {
        Self {
            control_port: config::DEFAULT_CONTROL_PORT,
            media_port: config::DEFAULT_MEDIA_PORT,
            bitrate_kbps: config::DEFAULT_BITRATE_KBPS,
            token: None,
            static_client: None,
            sdp_out: None,
            compat_ts: Vec::new(),
            name: hostname(),
            capture: None,
            no_discovery: false,
            no_qr: false,
            encrypt: false,
            uplink: false,
            uplink_port: config::DEFAULT_UPLINK_PORT,
            keep_speakers: false,
            virtual_sink: false,
        }
    }
}

/// What this invocation of `ausha` should do.
pub enum Invocation {
    Run(Cli),
    Mute,
    Unmute,
}

pub const USAGE: &str = "\
ausha - stream desktop audio to receivers on the local network

Usage: ausha [options]
       ausha mute
       ausha unmute

Commands:
  mute                    Mute the phone microphone on a sender that is
                          already running. The capture device stays present
                          and produces silence
  unmute                  Unmute that microphone

  GNOME and KDE can bind the microphone-mute key to these commands, for
  example a custom shortcut for XF86AudioMicMute that runs `ausha mute`.
  Ausha does not grab keys itself.

Options:
  --control-port <port>   TCP control channel port (default 6996)
  --media-port <port>     UDP media port receivers punch and listen on (default 6997)
  --bitrate <kbps>        Opus bitrate (default 128)
  --token <token>         Fixed pairing token instead of a freshly generated one
  --static-client <addr>  Always send media to this ip:port, no handshake required
  --sdp-out <path>        Write an SDP for --static-client, playable with ffplay
  --compat-ts <ip:port>   Also push MPEG-TS to this address for mpv or VLC.
                          Repeatable. No pairing needed, so only use it on a
                          network you trust. Play it with:
                            mpv udp://0.0.0.0:<port>
  --capture <device>      Capture this device instead of the detected one
  --encrypt               Encrypt the media payload with ChaCha20-Poly1305,
                          keyed by the pairing token. Ausha receivers follow
                          automatically; ffplay and --sdp-out cannot
  --virtual-sink          Create an output named ausha_out that plays nowhere,
                          make it the default and stream it, so audio is heard
                          only on receivers. Removed, and the old default put
                          back, when the sender stops. Linux only
  --uplink                Accept a receiver's microphone and publish it as a
                          capture device named ausha_in, so a call taken on this
                          machine can be spoken into from the phone. One
                          receiver at a time. Linux only
  --uplink-port <port>    UDP port the microphone arrives on (default 6998)
  --keep-speakers         Keep playing through this machine's speakers while
                          receivers are connected, instead of muting them.
                          Muting is Linux only
  --name <name>           Name advertised to receivers (default this host)
  --no-discovery          Do not advertise over mDNS
  --no-qr                 Do not print the pairing QR code
  -h, --help              Show this message
";

pub fn parse() -> Result<Invocation, String> {
    parse_from(std::env::args().skip(1))
}

pub fn parse_from<I, S>(args: I) -> Result<Invocation, String>
where
    I: IntoIterator<Item = S>,
    S: AsRef<str>,
{
    let collected: Vec<String> = args
        .into_iter()
        .map(|arg| arg.as_ref().to_string())
        .collect();
    match collected.first().map(String::as_str) {
        Some("mute") => {
            reject_extra("mute", collected.into_iter().skip(1))?;
            return Ok(Invocation::Mute);
        }
        Some("unmute") => {
            reject_extra("unmute", collected.into_iter().skip(1))?;
            return Ok(Invocation::Unmute);
        }
        _ => {}
    }

    let mut cli = Cli::default();
    let mut args = collected.into_iter();

    while let Some(flag) = args.next() {
        let mut value = || {
            args.next()
                .ok_or_else(|| format!("{flag} requires a value"))
        };
        match flag.as_str() {
            "-h" | "--help" => {
                print!("{USAGE}");
                std::process::exit(0);
            }
            "--control-port" => cli.control_port = parse_with(&flag, &value()?)?,
            "--media-port" => cli.media_port = parse_with(&flag, &value()?)?,
            "--bitrate" => cli.bitrate_kbps = parse_with(&flag, &value()?)?,
            "--token" => cli.token = Some(value()?),
            "--static-client" => cli.static_client = Some(parse_with(&flag, &value()?)?),
            "--sdp-out" => cli.sdp_out = Some(PathBuf::from(value()?)),
            "--compat-ts" => cli.compat_ts.push(parse_with(&flag, &value()?)?),
            "--name" => cli.name = value()?,
            "--capture" => cli.capture = Some(value()?),
            "--no-discovery" => cli.no_discovery = true,
            "--no-qr" => cli.no_qr = true,
            "--encrypt" => cli.encrypt = true,
            "--uplink" => cli.uplink = true,
            "--uplink-port" => cli.uplink_port = parse_with(&flag, &value()?)?,
            "--keep-speakers" => cli.keep_speakers = true,
            "--virtual-sink" => cli.virtual_sink = true,
            other => return Err(format!("unknown argument: {other}")),
        }
    }

    if cli.sdp_out.is_some() && cli.static_client.is_none() {
        return Err("--sdp-out requires --static-client".to_string());
    }
    if cli.virtual_sink && cli.capture.is_some() {
        return Err("--virtual-sink and --capture both choose what to stream".to_string());
    }
    Ok(Invocation::Run(cli))
}

fn reject_extra(command: &str, mut args: impl Iterator<Item = String>) -> Result<(), String> {
    match args.next() {
        Some(extra) => Err(format!("{command} takes no arguments, got {extra:?}")),
        None => Ok(()),
    }
}

fn parse_with<T: std::str::FromStr>(flag: &str, value: &str) -> Result<T, String> {
    value
        .parse()
        .map_err(|_| format!("{flag}: invalid value {value:?}"))
}

fn hostname() -> String {
    std::fs::read_to_string("/etc/hostname")
        .map(|name| name.trim().to_string())
        .ok()
        .filter(|name| !name.is_empty())
        .unwrap_or_else(|| "ausha".to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn mute_and_unmute_are_commands_for_a_running_sender() {
        assert!(matches!(parse_from(["mute"]).unwrap(), Invocation::Mute));
        assert!(matches!(
            parse_from(["unmute"]).unwrap(),
            Invocation::Unmute
        ));
    }

    #[test]
    fn mute_rejects_extra_arguments() {
        assert!(parse_from(["mute", "now"]).is_err());
    }

    #[test]
    fn uplink_stays_off_unless_asked() {
        match parse_from(Vec::<String>::new()).unwrap() {
            Invocation::Run(cli) => assert!(!cli.uplink),
            _ => panic!("expected a sender run"),
        }
        match parse_from(["--uplink"]).unwrap() {
            Invocation::Run(cli) => assert!(cli.uplink),
            _ => panic!("expected a sender run"),
        }
    }
}
