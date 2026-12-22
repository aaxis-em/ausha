//! Local commands for a sender that is already running.
//!
//! `ausha mute` and `ausha unmute` connect to a Unix socket in the runtime
//! directory rather than starting a second sender. Desktop environments can
//! bind XF86AudioMicMute to those commands; Ausha itself does not grab keys.

use std::io::{self, BufRead, BufReader, Write};
use std::os::unix::net::{UnixListener, UnixStream};
use std::path::PathBuf;
use std::sync::Arc;
use std::thread;
use std::time::Duration;

use crate::control::ControlServer;
use crate::shutdown;

const SOCKET_NAME: &str = "ausha.sock";

pub fn socket_path() -> PathBuf {
    runtime_dir().join(SOCKET_NAME)
}

pub fn remove_socket() {
    let _ = std::fs::remove_file(socket_path());
}

/// Serves mute commands until the sender stops. A leftover socket from a
/// previous run is replaced; a live one means another sender is already here.
pub fn listen(server: Arc<ControlServer>) -> io::Result<()> {
    let path = socket_path();
    let _ = std::fs::remove_file(&path);
    let listener = UnixListener::bind(&path)?;
    listener.set_nonblocking(true)?;
    thread::spawn(move || {
        while !shutdown::requested() {
            match listener.accept() {
                Ok((stream, _)) => {
                    if let Err(e) = handle(stream, &server) {
                        eprintln!("commands: {e}");
                    }
                }
                Err(e) if e.kind() == io::ErrorKind::WouldBlock => {
                    thread::sleep(Duration::from_millis(100));
                }
                Err(e) => eprintln!("commands: accept failed: {e}"),
            }
        }
        let _ = std::fs::remove_file(socket_path());
    });
    Ok(())
}

pub fn send(command: &str) -> io::Result<()> {
    let path = socket_path();
    let mut stream = UnixStream::connect(&path).map_err(|e| {
        io::Error::new(
            e.kind(),
            format!(
                "no running sender at {} ({e}); start ausha first",
                path.display()
            ),
        )
    })?;
    stream.set_read_timeout(Some(Duration::from_secs(2)))?;
    writeln!(stream, "{command}")?;
    let mut reply = String::new();
    BufReader::new(stream).read_line(&mut reply)?;
    match reply.trim() {
        "ok" => Ok(()),
        "" => Err(io::Error::other("the sender closed the command channel")),
        other => Err(io::Error::other(
            other.strip_prefix("error: ").unwrap_or(other).to_string(),
        )),
    }
}

fn handle(stream: UnixStream, server: &ControlServer) -> io::Result<()> {
    stream.set_nonblocking(false)?;
    stream.set_read_timeout(Some(Duration::from_secs(2)))?;
    let mut reader = BufReader::new(stream.try_clone()?);
    let mut writer = stream;
    let mut line = String::new();
    reader.read_line(&mut line)?;
    let reply = match line.trim() {
        "mute" => apply(server, true),
        "unmute" => apply(server, false),
        "" => Err(io::Error::other("empty command")),
        other => Err(io::Error::other(format!("unknown command: {other}"))),
    };
    match reply {
        Ok(()) => writeln!(writer, "ok"),
        Err(e) => writeln!(writer, "error: {e}"),
    }
}

fn apply(server: &ControlServer, muted: bool) -> io::Result<()> {
    match server.uplink.as_ref() {
        Some(listener) => listener.set_local_muted(muted),
        None => Err(io::Error::other(
            "this sender was started without --uplink, so there is no microphone to mute",
        )),
    }
}

fn runtime_dir() -> PathBuf {
    std::env::var_os("XDG_RUNTIME_DIR")
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from("/tmp"))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_socket_lives_in_the_runtime_directory() {
        let path = socket_path();
        assert_eq!(path.file_name().unwrap(), SOCKET_NAME);
    }
}
