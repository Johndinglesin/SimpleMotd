# SimpleMotd

SimpleMotd is a Paper and Purpur plugin for Minecraft 26.3. It includes a password-protected browser editor for server-list messages, line colors, per-message icons, optional rotation, a Modrinth update checker, and bStats metrics.

The plugin is made by JohnDinglesin. The web editor runs inside the Minecraft server and saves its settings in the plugin data folder.

## Requirements

- Paper 26.3 or Purpur 26.3
- Java 25 or newer
- TCP port 8765 available for the editor, unless another port is configured

## Install and sign in

1. Copy `SimpleMotdbeta0.1.3.jar` to the server's `plugins` directory.
2. Start the server. SimpleMotd creates `plugins/SimpleMotd/config.yml` and generates a password if `web.password` is blank.
3. Open that config file and copy the value of `web.password`.
4. On the server computer, open `http://127.0.0.1:8765` and enter the password.

The password is kept in the config file as plain text. The page does not store it in the browser. It is required again after every page refresh. Changing the password in the config takes effect after a server restart.

The editor binds to the loopback address by default, so it can only be opened on the server computer. To use it from another computer, change `web.host` to a reachable address and allow the port through the host firewall. The web server uses HTTP, not HTTPS. Keep remote access on a private network with trusted administrators and do not expose it to the public internet.

## Edit messages

Each message has a name and two plain text lines. Enter the words directly; do not type Minecraft color codes. The controls under each line let you choose a solid color or set the two ends of a gradient. The first and second lines have separate settings. The gradient display updates as its end colors change.

The preview shows the two lines with their selected colors and the message's icon in a server-list style row. Minecraft has a small display area and can shorten long text depending on the client and available space.

## Icons

Each MOTD profile can have its own icon. Select a profile, choose a PNG, JPEG, or GIF, and SimpleMotd converts it to a 64 by 64 PNG. Uploads are limited to 4 MB and 16 million source pixels. Files are stored in `plugins/SimpleMotd/icons/` using the profile ID as the file name. Select **Use default** to remove the current profile's custom icon.

Images are scaled to a square. A square source image gives the most predictable result. The original upload is not retained.

## Rotation and profile deletion

Rotation is off by default. With rotation off, the editor shows only the active message. Turn on **Rotate messages** to see the saved profiles, the add button, and an X button on each profile. The X removes that profile and its icon file. At least one profile is kept. SimpleMotd supports up to 12 profiles and uses each profile's own text styling and icon when it appears in rotation.

## Configuration

The main settings in `plugins/SimpleMotd/config.yml` look like this:

```yaml
web:
  host: 127.0.0.1
  port: 8765
  password: generated-value-is-saved-here
updater:
  enabled: true
metrics:
  enabled: true
rotation:
  enabled: false
  interval-seconds: 60
active: 0
motds:
  - id: 92a3e5bc-6f04-4d43-95fb-0ba7e12e22b1
    name: Welcome
    lines:
      - Welcome to the server
      - A place to build together
    colors: ['#FFFFFF', '#AAAAAA']
    gradients: [false, true]
    gradientStarts: ['#EEEEEE', '#80D8FF']
    gradientEnds: ['#777777', '#B388FF']
    icon: ''
```

`web.host` and `web.port` set the editor's bind address and port. `web.password` is the editor password. If it is empty at startup, the plugin generates a random password and writes it to the config. `updater.enabled` controls the Modrinth updater. `metrics.enabled` controls bStats telemetry. Both settings take effect after a server restart. Rotation advances at the number of seconds in `rotation.interval-seconds`; the minimum is five seconds. `active` is the zero-based current profile index. The `motds` list holds each message and its two line styles. Use the web page to edit the profile list and style fields.

## Modrinth auto-updater

`updater.enabled` controls the update check and automatic download. It is enabled by default. On each server start, SimpleMotd checks the public Modrinth project `simplemotd-johndinglesin` for a newer listed release that matches the running Paper or Purpur platform and Minecraft version. The request and download run on a background thread. Only JAR files with a SHA-512 hash from the Modrinth response are accepted. The download is limited to 128 MB and the hash is checked before the JAR is moved into `plugins/update/` with the installed plugin JAR's filename. Paper applies that staged file on the next restart. This check runs at startup; disabling it with `updater.enabled: false` prevents network requests from the updater.

The Modrinth listing must be public and contain releases tagged for Paper or Purpur and the server's exact Minecraft version. If the slug has not been published yet, the check logs the HTTP status and does not download anything.

## bStats metrics

SimpleMotd includes the bStats Bukkit library and reports under the SimpleMotdBeta bStats project (plugin ID `35718`). Set `metrics.enabled: false` in `plugins/SimpleMotd/config.yml` to stop this plugin from sending metrics. Set it to `true` to enable them again. Restart the server after changing this value. The bStats global setting in `plugins/bStats/config.yml` can also disable metrics for every plugin using bStats.

## Upgrading from earlier beta versions

SimpleMotd 0.1.2 and later reads profiles saved by 0.1.1 and carries their shared color or gradient settings over to both lines. If the 0.1.0 top-level icon points to `icons/server-icon.png`, SimpleMotd copies it to the first profile's icon file. Legacy ampersand color codes such as `&f` are removed from saved lines while settings load; use the color controls instead.

## Build from source

The project uses Gradle and Java 25. Run this in the project directory:

```sh
gradle build
```

The JAR is written to `build/libs/SimpleMotdbeta0.1.3.jar`. Paper's API is compile-only. Gson and bStats are packaged and relocated inside the plugin to prevent conflicts with other plugins.

## Technical details

The plugin uses the JDK `HttpServer` to serve the bundled page and handle settings and image requests. The settings and icon endpoints require the configured password on every request. The password is checked on the server and is not saved by the browser. Settings are written as YAML. Uploaded images are resized and loaded using the Bukkit server-icon API. The active message is applied during `ServerListPingEvent`. The updater uses Modrinth's project-version API and stages hash-verified files for Paper's update-folder handling.

References: [Modrinth project versions API](https://docs.modrinth.com/api/operations/getprojectversions/), [Modrinth API overview and user-agent guidance](https://docs.modrinth.com/api/), [Paper plugin update folder](https://docs.papermc.io/paper/updating/), and [bStats](https://bstats.org/).
