<p align="center">
  <img src="assets/ausha@2x.png" alt="" width="89">
</p>

<h1 align="center">Ausha</h1>

<p align="center">
  Phone as headset for Linux — two-way audio over Wi-Fi.
</p>

<p align="center">
  Play your computer's sound on your phone — and use your phone as the
  computer's microphone.
</p>

<p align="center">
  <a href="https://aaxis-em.github.io/ausha/">Website</a>
</p>

---

## Two things it does

**Listen.** Whatever your computer is playing — music, a video, a call — comes
out of your phone, or another computer, on the same WiFi.

**Call mode.** Your phone's microphone goes back the other way, so the phone
becomes a wireless headset for a call you take on the computer.

## How it works

```
       your computer                              your phone
   ┌──────────────────┐                      ┌──────────────────┐
   │  music, video,   │ ─────  sound  ─────▶ │     speaker      │
   │    your call     │                      │                  │
   │                  │ ◀──  your voice  ─── │    microphone    │
   └──────────────────┘      (call mode)     └──────────────────┘
                            same WiFi
```

The computer captures what it is already playing and sends it to the phone. In
call mode the phone sends its microphone back, and the computer offers that to
your call app as an input device named **Ausha (phone microphone)**.

---

# Install

Linux packages and the Android app are published. Ubuntu 26.04, Ubuntu 26.10,
Debian Testing, Fedora 44 and Fedora 45 can install Ausha from the
[Open Build Service repositories](https://build.opensuse.org/project/show/home:aaxis0em:ausha).
Ubuntu 24.04, Debian 13, Mint, RHEL, openSUSE and Arch still install a
downloaded file from the
[releases page](https://github.com/aaxis-em/ausha/releases). There is not yet
an AUR package, so Arch does not get Ausha from `paru -S ausha`.

The download commands below use **0.1.7**. If a newer release is on the page,
use those filenames instead.

## On the computer

### From the repositories

Ubuntu 26.04:

```bash
curl -fsSL https://download.opensuse.org/repositories/home:/aaxis0em:/ausha/xUbuntu_26.04/Release.key \
  | gpg --dearmor | sudo tee /usr/share/keyrings/home-aaxis0em-ausha.gpg >/dev/null
echo 'deb [signed-by=/usr/share/keyrings/home-aaxis0em-ausha.gpg] http://download.opensuse.org/repositories/home:/aaxis0em:/ausha/xUbuntu_26.04/ /' \
  | sudo tee /etc/apt/sources.list.d/home:aaxis0em:ausha.list
sudo apt update
sudo apt install ausha
```

On Ubuntu 26.10, use `xUbuntu_26.10` in those URLs. On Debian Testing, use
`Debian_Testing`.

Fedora 44:

```bash
sudo dnf config-manager addrepo --from-repofile=https://download.opensuse.org/repositories/home:/aaxis0em:/ausha/Fedora_44/home:aaxis0em:ausha.repo
sudo dnf install ausha
```

On Fedora 45, use `Fedora_45` in that URL. After the repository is enabled,
updates are `sudo apt update && sudo apt install ausha` or
`sudo dnf upgrade ausha`.

### From a downloaded file

Debian, Ubuntu or Mint:

```bash
sudo apt install ./ausha_0.1.7_amd64.deb
```

Fedora, RHEL or openSUSE:

```bash
sudo dnf install ./ausha-0.1.7-1.x86_64.rpm
```

Arch, or any other distribution — a static build that needs no libraries:

```bash
tar xf ausha-0.1.7-x86_64-linux-musl.tar.gz
cd ausha-0.1.7-x86_64-linux-musl
sudo ./install.sh                   # or: prefix=$HOME/.local ./install.sh
```

There is an AppImage too, if you would rather not install anything:

```bash
chmod +x ausha-0.1.7-x86_64.AppImage
./ausha-0.1.7-x86_64.AppImage              # the sender
./ausha-0.1.7-x86_64.AppImage recv --help  # the receiver
```

You need **ffmpeg** built with libopus and **pactl** on the machine. The `.deb`
and `.rpm` pull both in. The tarball and AppImage tell you if they are missing.

Build from source if you want a development binary. That needs Rust and cmake:

```bash
cargo build --release
```

That leaves the binaries in `target/release/`. To build the packages themselves,
see [packaging/README.md](packaging/README.md).

## On the phone

Install **Ausha** from
[F-Droid](https://f-droid.org/packages/com.ausha.receiver/).

To build the app yourself, see [step 2 below](#2-put-the-app-on-your-phone).

---

# How to use it

## 1. Start it on the computer

To listen only:

```bash
ausha
```

For calls as well:

```bash
ausha --uplink
```

To send sound to the phone only, not through this computer's speakers:

```bash
ausha --virtual-sink
```

That adds an output named **Ausha (phone speaker)** and makes it the default until the sender stops. To send only some apps, point those apps at that output and leave the rest on the computer speakers.

It prints a pairing code and a QR code. Leave it running.

> Needs Linux and ffmpeg built with `libopus`. Windows builds are available as
> a speaker-only `.zip` (`ausha.exe` and `ausha-recv.exe`) that requires
> `ffmpeg` with `libopus` and a DirectShow loopback device
> (`virtual-audio-capturer` or Stereo Mix); `--virtual-sink`, `--uplink`,
> speaker muting, and `ausha mute`/`unmute` are Linux-only. Verified under
> Wine; not yet tested on native Windows.

## 2. Put the app on your phone

Install **Ausha** from
[F-Droid](https://f-droid.org/packages/com.ausha.receiver/).

To build it yourself:

1. Open the `android/` folder in Android Studio.
2. On the phone, turn on **USB debugging**, and plug it into the computer.
3. Press **Run**.

Or from the command line, which needs the Android SDK, the NDK and
[`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk):

```bash
cd android && ./gradlew :app:installDebug
```

## 3. Connect

Tap **Scan QR** in the app and point it at the code on your screen. Sound
starts straight away.

**For calls**, start the sender with `--uplink`, swipe to **Phone**
in the app, then pick **Ausha (phone microphone)** as the microphone in Zoom,
Discord, Meet — whatever you are calling from. Mute from the phone with
**Mute**, or from the computer while the sender is running:

```bash
ausha mute
ausha unmute
```

The capture device stays in the input list and produces silence. GNOME and KDE
can bind the microphone-mute key to those commands — a custom shortcut for
`XF86AudioMicMute` that runs `ausha mute`, and another that runs `ausha unmute`
if the key does not toggle. Ausha does not grab keys itself.

> **Use headphones on the phone for calls.** Speakerphone echo cancellation
> has not been confirmed on real hardware yet, so without headphones the
> person you are talking to may hear themselves.

> **Bluetooth headphones on the phone add delay.** Ausha reaches the phone
> over Wi-Fi. If the phone then plays through Bluetooth headphones, those
> headphones add another 100–200 ms that Ausha cannot remove. Wired or
> USB-C headphones keep the delay down.

## Or listen on another computer

No app needed. Use the address and code the sender printed:

```bash
ausha-recv --host <ip> --token <code>
```

## Remote desktop / Citrix

If the call lives on a remote desktop — Citrix, RDP, or similar — run Ausha
on the Linux machine in front of you, the one running the remote-desktop
client. The phone talks to that local machine. Installing Ausha inside the
remote session is often blocked, and the phone cannot sit on that remote
desktop anyway.

1. On the local machine, start the sender with `--uplink`.
2. Pair the phone and swipe to **Phone**, as above.
3. In the remote-desktop client, allow the session to play sound on this
   computer and to use this computer's microphone. Company policy can turn
   either of those off. On Citrix Workspace for Linux, also turn on
   **Mic and Webcam** in Preferences; that option is off by default.
4. Inside the session, pick **Ausha (phone microphone)** if that name
   appears. Current Citrix Workspace for Linux shows local devices by name.
   If the session only shows a generic redirected device such as
   **Citrix HDX Audio**, set **Ausha (phone microphone)** as this computer's
   default input first, then reconnect the session.
5. Use headphones on the phone.

Citrix (or the other client) then plays the remote call on this computer,
Ausha sends that sound to the phone, and the phone's microphone goes back
into the session.

---

## Options

On the computer, `ausha`:

| Flag | What it does |
|---|---|
| `--uplink` | Also take the phone's microphone. Needed for call mode |
| `mute` / `unmute` | Silence or restore that microphone on a sender that is already running |
| `--virtual-sink` | Play audio only on the phone, not on this computer. Adds an output named **Ausha (phone speaker)** and makes it the default until the sender stops |
| `--encrypt` | Encrypt the audio |
| `--token <code>` | Reuse a pairing code instead of a new one each start |
| `--bitrate <kbps>` | Audio quality. Default 128 |
| `--no-qr` | Do not print the QR code |
| `--help` | Everything else |

On another computer, `ausha-recv`:

| Flag | What it does |
|---|---|
| `--host <ip>` and `--token <code>` | Required. Both are on the sender's screen |
| `--latency low`, `balanced` or `stable` | Less delay, or more resilience on bad WiFi |
| `--help` | Everything else |

---

## If it does not connect

| What you see | What it is |
|---|---|
| It just times out | The firewall. Allow TCP 6996 and UDP 6997 |
| It times out, but `ping` works | Your WiFi blocks device-to-device traffic. Common on guest networks — use another one |
| `invalid pairing token` | The code changes every time the sender starts. Use the one on screen now, or pin it with `--token` |
| No senders listed in the app | Your router blocks mDNS. Scan the QR code instead |
| Crackling, or `underruns` counting up | The link is genuinely struggling. Try `--bitrate 96`, or `--latency stable` on the receiver |
| Call mode says no microphone | The sender was started without `--uplink` |

---

## More

- **[arch.md](arch.md)** — how it is built, and how to run it the awkward ways:
  playing the stream in `ffplay` or mpv, encrypting it, soaking several
  receivers at once.
- **[plan.md](plan.md)** — what is done and what is next.
- **[packaging/README.md](packaging/README.md)** — building the Linux packages,
  and what each format is for.
- **[fdroid/README.md](fdroid/README.md)** — cutting a release of the Android
  app and publishing it on F-Droid.
- Tests: `cargo test`.

Recommended GitHub topics for this repository: `linux`, `android`, `headset`,
`pulseaudio`, `pipewire`.

---

## License

[GPL-3.0-or-later](LICENSE).
