# Publishing Ausha to distro repositories

This is the maintainer path for AUR, Fedora COPR, and the Open Build
Service repositories. AUR and COPR are still unpublished. OBS is live at
`home:aaxis0em:ausha`. Do not treat a GitHub `.deb` or `.rpm` download as
a distro repository.

Official Debian and Fedora archives are out of scope. Those need a sponsor,
a full licence review of every crate, and a packaging style this tree does
not follow.

The sender is not a Flatpak. Call mode loads a PulseAudio module on the host
daemon and spawns `ffmpeg`; a Flatpak sandbox permits neither.

GitHub releases remain the place for the prebuilt `.deb`, `.rpm`, AppImage
and musl tarball. See [README.md](README.md).

## Version bump checklist

Do this before any of the publish steps below. The workspace version is
`[workspace.package] version` in the root `Cargo.toml`.

1. Bump `Cargo.toml`, tag `vX.Y.Z`, and wait for the GitHub release. Distro
   packages build from that tag, not from `dist/`.
2. `packaging/aur/PKGBUILD`: set `pkgver`, reset `pkgrel=1`, run `updpkgsums`,
   then `makepkg --printsrcinfo > .SRCINFO`.
3. `packaging/ausha-copr.spec`: set `Version`, add a `%changelog` entry.
4. `packaging/debian/changelog`: a new `0.1.5-1`-style entry. Keep the suite
   `UNRELEASED` in git; the upload series is chosen at publish time.
5. `packaging/ausha.spec`: a new `%changelog` entry if the GitHub `.rpm` is
   rebuilt. That spec still installs a prebuilt tree.
6. `packaging/appimage/*.appdata.xml`: a new `<release>` entry.

`makepkg`, `updpkgsums`, `copr-cli` and `dput` are publish tools. Run them
only when you mean to upload.

## AUR

The AUR package name is `ausha`. It is unpublished as of this writing.

### Prerequisites

- An AUR account with an SSH key registered at
  <https://aur.archlinux.org/>
- Arch packages: `base-devel`, `git`, `cargo`, `cmake`
- The GitHub tag `vX.Y.Z` already exists

### Publish

Work in a clone of the AUR repository, not in this tree:

```bash
git clone ssh://aur@aur.archlinux.org/ausha.git aur-ausha
cd aur-ausha
```

On the first publish the clone is empty. Copy the recipe from this repository
after the version bump:

```bash
cp /path/to/ausha/packaging/aur/PKGBUILD .
cp /path/to/ausha/packaging/aur/.SRCINFO .
```

Then, still in `aur-ausha`, refresh the checksum against the tag that GitHub
is serving today and rebuild the metadata:

```bash
updpkgsums
makepkg --printsrcinfo > .SRCINFO
makepkg -f
namcap PKGBUILD
namcap ausha-*.pkg.tar.zst
git add PKGBUILD .SRCINFO
git commit -m "ausha 0.1.5"
git push
```

`updpkgsums` is required at publish time even though this tree already
records a sha256: GitHub has historically regenerated tag archives, and a
mismatch fails the AUR build.

Users then install with `paru -S ausha` or `yay -S ausha`.

## Fedora COPR

Use `packaging/ausha-copr.spec`. It compiles the GitHub tag with cargo.

`packaging/ausha.spec` installs binaries that `scripts/package.sh` already
built. COPR mock does not run that script, so that spec is the wrong recipe
for COPR.

### Prerequisites

- A Fedora Account: <https://accounts.fedoraproject.org/>
- COPR: <https://copr.fedorainfracloud.org/>
- `sudo dnf install copr-cli rpm-build`
- An API token from <https://copr.fedorainfracloud.org/api/> saved as
  `~/.config/copr`

Leave **Enable internet access during builds** on. The spec runs
`cargo build --locked`, which fetches crates.

The GitHub tag must exist. Fedora's `rust` package must be 1.85 or newer
(edition 2024).

### Publish

Create the project once:

```bash
copr-cli create ausha \
  --chroot fedora-44-x86_64 \
  --chroot fedora-45-x86_64 \
  --chroot fedora-44-aarch64 \
  --chroot fedora-45-aarch64 \
  --enable-net on \
  --description 'Stream desktop audio to receivers on the local network' \
  --instructions 'sudo dnf copr enable YOUR_FEDORA_USER/ausha && sudo dnf install ausha'
```

Those chroots are Fedora 44 and 45, the supported releases as of December
2026. Drop or add chroots to match what COPR currently offers. Then
build a source RPM from this repository and submit it:

```bash
spectool -g packaging/ausha-copr.spec
rpmbuild -bs packaging/ausha-copr.spec \
  --define "_sourcedir $PWD" \
  --define "_srcrpmdir $PWD"
copr-cli build YOUR_FEDORA_USER/ausha ausha-0.1.5-1*.src.rpm
```

`spectool` ships in `rpmdevtools`. After the COPR build succeeds, users run:

```bash
sudo dnf copr enable YOUR_FEDORA_USER/ausha
sudo dnf install ausha
```

A later version is the same `rpmbuild -bs` and `copr-cli build` after the
checklist above. Do not upload the GitHub `.rpm` as a COPR build; that file
is a binary package, and COPR rebuilds from source.

## Debian and Ubuntu

**Primary path: Open Build Service (OBS).** One project can publish apt
repositories for Debian and Ubuntu.

**Alternative: Launchpad PPA.** Ubuntu only. Same source package, different
upload target.

The live apt and dnf repositories are on OBS:

- Project: <https://build.opensuse.org/project/show/home:aaxis0em:ausha>
- Ubuntu 26.04, Ubuntu 26.10, Debian Testing
- Fedora 44 and Fedora 45, x86_64 and aarch64

The files under `packaging/debian/` are the source-package metadata.
Debian tools expect that directory to be named `debian/` at the root of
the unpacked source. `packaging/obs/ausha.spec` is the RPM recipe OBS
builds; it expects a vendored tarball and stays offline.

Launchpad and OBS compile with no network. Vendor the crates into the orig
tarball. Ausha uses let-chains and `is_multiple_of`, so the builder needs
`rustc` 1.88 or newer. Ubuntu 24.04 (`rustc` 1.75) and Debian 13
(`rustc` 1.85) cannot compile this tree.

### Prerequisites

- `sudo apt install debhelper cargo rustc cmake devscripts dput-ng`
- `rustc` and `cargo` 1.88 or newer
- For OBS: an account at <https://build.opensuse.org/> and `osc`
- For a PPA: a Launchpad account, a GPG key uploaded to Launchpad, and
  `dput`

### Build the source package

From a checkout of this repository, with the matching GitHub tag:

```bash
version=0.1.6
workdir=$(mktemp -d)
curl -fsSL -o "$workdir/ausha_${version}.orig.tar.gz" \
  "https://github.com/aaxis-em/ausha/archive/refs/tags/v${version}.tar.gz"
tar -C "$workdir" -xf "$workdir/ausha_${version}.orig.tar.gz"
cd "$workdir/ausha-${version}"
cargo vendor vendor
cp -a /path/to/ausha/packaging/debian .
# Point cargo at vendor/ so the orig tarball is self-contained.
mkdir -p .cargo
cat > .cargo/config.toml <<'EOF'
[source.crates-io]
replace-with = "vendored-sources"

[source.vendored-sources]
directory = "vendor"
EOF
tar -C "$workdir" --create --gzip \
  --file "$workdir/ausha_${version}.orig.tar.gz" "ausha-${version}"
dch -v "${version}-1" --distribution resolute \
  "Rebuild for the distro repository."
debuild -S -sa
```

Use `resolute` (Ubuntu 26.04) or `forky` (Debian Testing) as the changelog
distribution for the upload you are making. Keep `rust-toolchain.toml` in
the orig tarball; the Debian rules and the OBS spec remove it at build
time so the distro compiler is used. Copy `packaging/debian/` in unless
the unpacked tree already has `debian/` at the root.

`debuild -S` writes `ausha_${version}-1.dsc` and the related files next to
the orig tarball.

### Publish to OBS (primary)

The project is `home:aaxis0em:ausha`. Upload the Debian source package,
the vendored tarball, and `packaging/obs/ausha.spec`:

```bash
osc checkout home:aaxis0em:ausha ausha
cd home:aaxis0em:ausha/ausha
cp /path/to/ausha_${version}-1.dsc \
   /path/to/ausha_${version}.orig.tar.gz \
   /path/to/ausha_${version}-1.debian.tar.xz \
   /path/to/ausha-${version}.tar.gz \
   /path/to/ausha/packaging/obs/ausha.spec .
osc addremove
osc commit -m "ausha ${version}"
```

`ausha-${version}.tar.gz` is the same vendored archive as the orig
tarball, named for the RPM spec.

Users install from the published repositories:

```bash
# Ubuntu 26.04. Use xUbuntu_26.10 or Debian_Testing for those series.
curl -fsSL https://download.opensuse.org/repositories/home:/aaxis0em:/ausha/xUbuntu_26.04/Release.key \
  | gpg --dearmor | sudo tee /usr/share/keyrings/home-aaxis0em-ausha.gpg >/dev/null
echo 'deb [signed-by=/usr/share/keyrings/home-aaxis0em-ausha.gpg] http://download.opensuse.org/repositories/home:/aaxis0em:/ausha/xUbuntu_26.04/ /' \
  | sudo tee /etc/apt/sources.list.d/home:aaxis0em:ausha.list
sudo apt update
sudo apt install ausha
```

```bash
# Fedora 44. Use Fedora_45 on that release.
sudo dnf config-manager addrepo --from-repofile=https://download.opensuse.org/repositories/home:/aaxis0em:/ausha/Fedora_44/home:aaxis0em:ausha.repo
sudo dnf install ausha
```

### Publish to a Launchpad PPA (alternative)

```bash
dput ppa:YOUR_LAUNCHPAD_USER/ausha ausha_${version}-1_source.changes
```

Create the PPA in Launchpad first. Users then:

```bash
sudo add-apt-repository ppa:YOUR_LAUNCHPAD_USER/ausha
sudo apt update
sudo apt install ausha
```

A PPA cannot publish Debian packages. Use OBS when Debian users matter.

## systemd user unit and desktop file

`packaging/ausha.service` starts the sender in the user session:

```bash
systemctl --user daemon-reload
systemctl --user enable --now ausha.service
journalctl --user -u ausha.service -f
```

The unit runs `ausha --no-qr` so the journal stays readable. The pairing
token is still printed; read it from the journal. For call mode:

```bash
systemctl --user edit ausha.service
```

and set:

```
[Service]
ExecStart=
ExecStart=/usr/bin/ausha --uplink --no-qr
```

The unit needs the user PulseAudio or PipeWire session. It is not a system
service.

`packaging/ausha.desktop` starts `ausha` in a terminal. There is no GUI.

The `v0.1.5` tag does not contain these two files. Distro recipes install
them when a later tag does. Until then, copy them by hand:

```bash
install -Dm644 packaging/ausha.service \
  ~/.config/systemd/user/ausha.service
install -Dm644 packaging/ausha.desktop \
  ~/.local/share/applications/ausha.desktop
```

## What not to do

- Do not publish a Flatpak of the sender.
- Do not upload to the official Debian or Fedora archives from this recipe.
- Do not point COPR at `packaging/ausha.spec`.
- Do not upload a GitHub `.deb` to a PPA; Launchpad rebuilds from source.
- Do not leave `sha256sums=('SKIP')` in the AUR `PKGBUILD` for a tagged
  tarball.
- Do not run `git push` to AUR, `copr-cli build`, `osc commit` or `dput`
  until the version bump checklist is done and a local build of that
  recipe has succeeded.
