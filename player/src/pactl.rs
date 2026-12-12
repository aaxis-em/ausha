//! Runs `pactl`, the PulseAudio control client PipeWire also answers.

use std::io;
use std::process::Command;

pub fn run(args: &[&str]) -> io::Result<String> {
    let output = Command::new("pactl")
        .args(args)
        .output()
        .map_err(|e| io::Error::other(format!("could not run pactl: {e}")))?;
    if !output.status.success() {
        return Err(io::Error::other(
            String::from_utf8_lossy(&output.stderr).trim().to_string(),
        ));
    }
    Ok(String::from_utf8_lossy(&output.stdout).into_owned())
}
