# COPR builds from source. packaging/ausha.spec installs a tree that
# scripts/package.sh already compiled, which COPR cannot use.

Name:           ausha
Version:        0.1.7
Release:        1%{?dist}
Summary:        Stream desktop audio to receivers on the local network

License:        GPL-3.0-or-later
URL:            https://github.com/aaxis-em/ausha
Source0:        %{url}/archive/refs/tags/v%{version}.tar.gz#/%{name}-%{version}.tar.gz

BuildRequires:  cargo
BuildRequires:  rust >= 1.85
BuildRequires:  gcc
BuildRequires:  cmake
BuildRequires:  systemd-rpm-macros

Requires:       (ffmpeg or ffmpeg-free)
Requires:       pulseaudio-utils
Requires:       iproute

Suggests:       alsa-utils

%description
Ausha captures whatever this computer is already playing and streams it as Opus
audio in RTP to receivers on the same network: the Ausha Android app, or
ausha-recv on another computer.

Call mode runs the traffic the other way as well, publishing a receiver's
microphone here as a capture device named ausha_in, so a call taken on this
machine can be spoken into from a phone.

This package contains both the sender (ausha) and the desktop receiver
(ausha-recv).

%prep
%autosetup -n %{name}-%{version}

%build
# COPR builders have network access, so cargo can fetch the locked crates.
# rust-toolchain.toml pins a version for Android; Fedora's rustc is the one
# that should compile this package.
export CARGO_TARGET_DIR=target
cargo build --release --locked -p player -p ausha-receiver

%install
: > %{name}.files
install -Dm755 target/release/ausha %{buildroot}%{_bindir}/ausha
install -Dm755 target/release/ausha-recv %{buildroot}%{_bindir}/ausha-recv

for page in ausha ausha-recv; do
    sed "s/@VERSION@/%{version}/" "packaging/$page.1" > "$page.1"
    install -Dm644 "$page.1" %{buildroot}%{_mandir}/man1/"$page.1"
done

install -Dm644 LICENSE %{buildroot}%{_datadir}/licenses/%{name}/LICENSE
install -Dm644 Readme.md %{buildroot}%{_docdir}/%{name}/Readme.md
install -Dm644 assets/ausha-icon.png \
    %{buildroot}%{_datadir}/icons/hicolor/512x512/apps/ausha.png

# The unit and desktop file land in the tree after the 0.1.5 tag.
if [ -f packaging/ausha.service ]; then
    install -Dm644 packaging/ausha.service \
        %{buildroot}%{_userunitdir}/ausha.service
    echo '%{_userunitdir}/ausha.service' >> %{name}.files
fi
if [ -f packaging/ausha.desktop ]; then
    install -Dm644 packaging/ausha.desktop \
        %{buildroot}%{_datadir}/applications/ausha.desktop
    echo '%{_datadir}/applications/ausha.desktop' >> %{name}.files
fi

%check
export CARGO_TARGET_DIR=target
cargo test --release --locked -p ausha-core -p ausha-client -p player

%files -f %{name}.files
%license %{_datadir}/licenses/%{name}/LICENSE
%doc %{_docdir}/%{name}/Readme.md
%{_bindir}/ausha
%{_bindir}/ausha-recv
%{_mandir}/man1/ausha.1*
%{_mandir}/man1/ausha-recv.1*
%{_datadir}/icons/hicolor/512x512/apps/ausha.png

%changelog
* Fri Jan 01 2027 Aaxis-em <aashishadhikari693@gmail.com> - 0.1.7-1
- Windows speaker-only zip, stateful Android config, and uplink availability.

* Tue Dec 22 2026 Aaxis-em <aashishadhikari693@gmail.com> - 0.1.6-1
- Mute, Connect/Streamer/Phone, and playback that stays up on a mode switch.

* Tue Dec 22 2026 Aaxis-em <aashishadhikari693@gmail.com> - 0.1.5-1
- Source-built package for COPR, from the v0.1.5 tag.
