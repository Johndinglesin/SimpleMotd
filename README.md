# SimpleMotd

SimpleMotd makes server MOTDs beautiful and super easy to manage using a simple web panel.
The editor uses a dark, grid-based layout with a live Minecraft server-list preview.

## Requirements

- Paper 26.3 or Purpur 26.3
- Java 25 or newer
- TCP port 8765 available for the editor, unless another port is configured

## Install and sign in

1. Copy `SimpleMotdbeta0.1.4.jar` to the server's `plugins` directory.
2. Start the server. SimpleMotd creates `plugins/SimpleMotd/config.yml` and generates a password if `web.password` is blank.
3. Open that config file and copy the value of `web.password`.
4. On the server computer, open `http://127.0.0.1:8765` and enter the password.

## Edit messages

Each message has a name and two plain text lines. Enter the words directly; do not type Minecraft color codes. The drop-down under each line lets you choose a solid color or set the two ends of a gradient. The first and second lines have separate settings. The gradient display updates as its end colors change.

## Icons

Each MOTD profile can have its own icon. Select a profile, choose a PNG, JPEG, or GIF, and SimpleMotd converts it to a 64 by 64 PNG. Uploads are limited to 4 MB and 16 million source pixels. Files are stored in `plugins/SimpleMotd/icons/` using the profile ID as the file name. Select **Use default** to remove the current profile's custom icon.

## Rotation and profile deletion

Rotation is off by default. With rotation off, the editor shows only the active MOTD. Turn on **Rotate messages** to see the saved motd's, the add button, and an X button on each MOTD. The X removes that MOTD and its icon file. SimpleMotd supports up to 12 MOTD'S when using rotation.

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

## Metrics
SimpleMotd has built-in opt-out metrics. For this, we use bStats. All metrics are publicly available at https://bstats.org/plugin/bukkit/SimpleMotdBeta/35718


I am working on making an icon/logo for my plugin, but I'm not really good at graphic design. I also used AI to check over my code for any mistakes. (This doesn't mean AI made the plugin; it just checked over all my code)
