//! The virtual speaker: a null sink that plays nowhere, made the default output
//! so the desktop's audio reaches receivers without sounding on this machine.

use std::io;
use std::sync::{Mutex, MutexGuard};

use crate::pactl;

pub const NAME: &str = "ausha_out";
const DESCRIPTION: &str = "Ausha (phone speaker)";

/// Tags the sinks this sender loads, so one left by a killed run can be told
/// apart from an `ausha_out` the user made and expects to keep.
const OWNER: &str = "ausha.owner=sender";

/// What this process changed and has not yet put back.
///
/// A sink outlives the process that loaded it and a signal runs no
/// destructors, so [`remove`] is the backstop called on the way out of `main`.
static CREATED: Mutex<Option<Created>> = Mutex::new(None);

struct Created {
    /// `None` when the sink was already there, which makes it the user's.
    module: Option<String>,
    previous_default: Option<String>,
}

/// Makes `ausha_out` the default output and returns the device to capture.
pub fn create() -> io::Result<String> {
    if !cfg!(target_os = "linux") {
        return Err(io::Error::other("--virtual-sink is Linux only"));
    }
    for stale in owned_modules(&pactl::run(&["list", "modules"])?) {
        eprintln!("virtual sink: removing the {NAME} left by an earlier run");
        unload(&stale);
    }

    let module = match has_sink(&pactl::run(&["list", "sinks", "short"])?, NAME) {
        true => {
            println!("virtual sink: using the existing {NAME}, which will be left in place");
            None
        }
        false => Some(load()?),
    };
    let previous_default = default_sink().filter(|sink| sink != NAME);
    // Recorded before switching, so a failed switch still unloads the sink.
    *lock() = Some(Created {
        module,
        previous_default,
    });

    pactl::run(&["set-default-sink", NAME])
        .map_err(|e| io::Error::other(format!("could not make {NAME} the default output: {e}")))?;
    println!("virtual sink: {NAME} is the default output while the sender runs");
    Ok(format!("{NAME}.monitor"))
}

/// Puts the old default output back and unloads the sink if this run made it.
///
/// The default is only restored while it is still `ausha_out`: a user who
/// picked another output meanwhile meant that choice to survive.
pub fn remove() {
    let Some(created) = lock().take() else {
        return;
    };
    if let Some(previous) = created.previous_default
        && default_sink().as_deref() == Some(NAME)
    {
        match pactl::run(&["set-default-sink", &previous]) {
            Ok(_) => println!("virtual sink: default output back to {previous}"),
            Err(e) => eprintln!("virtual sink: could not restore {previous}: {e}"),
        }
    }
    if let Some(module) = created.module {
        unload(&module);
        println!("virtual sink: {NAME} removed");
    }
}

fn load() -> io::Result<String> {
    let properties = format!("sink_properties='device.description=\"{DESCRIPTION}\" {OWNER}'");
    let module = pactl::run(&[
        "load-module",
        "module-null-sink",
        &format!("sink_name={NAME}"),
        &properties,
    ])
    .map_err(|e| io::Error::other(format!("pactl could not create {NAME}: {e}")))?;
    let module = module.trim().to_string();
    if module.is_empty() {
        return Err(io::Error::other("pactl returned no module id"));
    }
    Ok(module)
}

/// Unloads by module id rather than by sink name, which could take down a
/// sink somebody else loaded.
fn unload(module: &str) {
    if let Err(e) = pactl::run(&["unload-module", module]) {
        eprintln!("virtual sink: could not unload module {module}: {e}");
    }
}

fn default_sink() -> Option<String> {
    let name = pactl::run(&["get-default-sink"]).ok()?.trim().to_string();
    (!name.is_empty()).then_some(name)
}

/// Module ids of the `ausha_out` sinks a sender loaded, from `pactl list modules`.
fn owned_modules(listing: &str) -> Vec<String> {
    let ours = format!("sink_name={NAME}");
    let mut owned = Vec::new();
    let mut module = None;
    for line in listing.lines().map(str::trim) {
        if let Some(index) = line.strip_prefix("Module #") {
            module = Some(index.to_string());
        }
        if let Some(argument) = line.strip_prefix("Argument:")
            && argument.split_whitespace().any(|word| word == ours)
            && argument.contains(OWNER)
            && let Some(index) = module.take()
        {
            owned.push(index);
        }
    }
    owned
}

/// Whether `pactl list sinks short` lists a sink called `name`.
fn has_sink(listing: &str, name: &str) -> bool {
    listing
        .lines()
        .filter_map(|line| line.split_whitespace().nth(1))
        .any(|sink| sink == name)
}

/// Recovers from poisoning: the state is a module id and a sink name, which a
/// panic cannot leave half-written.
fn lock() -> MutexGuard<'static, Option<Created>> {
    CREATED.lock().unwrap_or_else(|e| e.into_inner())
}

#[cfg(test)]
mod tests {
    use super::*;

    const MODULES: &str = "\
Module #536870913
\tName: module-null-sink
\tArgument: sink_name=ausha_out sink_properties='device.description=\"Ausha (phone speaker)\" ausha.owner=sender'
\tUsage counter: n/a

Module #536870914
\tName: module-null-sink
\tArgument: sink_name=ausha_out sink_properties=device.description=Mine
\tUsage counter: n/a

Module #536870915
\tName: module-null-sink
\tArgument: sink_name=ausha_out_2 sink_properties='ausha.owner=sender'
\tUsage counter: n/a
";

    #[test]
    fn only_a_sink_a_sender_tagged_counts_as_left_over() {
        assert_eq!(owned_modules(MODULES), vec!["536870913".to_string()]);
    }

    #[test]
    fn a_sink_is_found_by_its_exact_name() {
        let sinks = "54\talsa_output.pci.analog-stereo\tPipeWire\ts32le 2ch 48000Hz\tSUSPENDED\n\
                     285\tausha_out_2\tPipeWire\tfloat32le 2ch 48000Hz\tSUSPENDED\n";
        assert!(!has_sink(sinks, NAME));
        assert!(has_sink(
            &format!("{sinks}286\tausha_out\tPipeWire\tx\tIDLE\n"),
            NAME
        ));
    }
}
