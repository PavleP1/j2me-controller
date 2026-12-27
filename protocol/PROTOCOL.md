# J2ME Controller Bridge Wire Protocol

Version 1 is a UTF-8, newline-delimited text protocol over Bluetooth Classic RFCOMM (SPP).

## Framing

Each message is one line ending in LF (optional CR before LF). Keep each line below 256 bytes so the Nokia client can parse it with a small fixed buffer.

## Messages

Android sends:

- `HELLO|1|<device-name>` — protocol greeting.
- `STATE|<seq>|<buttons-hex>|<lx>|<ly>|<rx>|<ry>|<lt>|<rt>` — complete controller snapshot.
- `EVENT|<seq>|<key-name>|<0-or-1>` — optional individual key transition.
- `PING|<seq>` — keepalive.

Nokia may send:

- `HELLO|1|NOKIA-E72` — client greeting.
- `PING|<seq>` — keepalive.
- `VIBRATE|<0-or-1>` — reserved; unsupported in initial release.

## STATE fields

- `seq`: unsigned decimal sequence number, incremented for each snapshot.
- `buttons-hex`: 32-bit button bitmask, lowercase or uppercase hexadecimal.
- `lx`, `ly`, `rx`, `ry`: signed integer axis values in range -1000..1000. Positive Y is down.
- `lt`, `rt`: trigger values in range 0..1000.

## Button bit assignments

| Bit | Button |
|---:|---|
| 0 | A |
| 1 | B |
| 2 | X |
| 3 | Y |
| 4 | LB |
| 5 | RB |
| 6 | VIEW |
| 7 | MENU |
| 8 | L3 |
| 9 | R3 |
| 10 | DPAD_UP |
| 11 | DPAD_DOWN |
| 12 | DPAD_LEFT |
| 13 | DPAD_RIGHT |
| 14 | SHARE |
| 15 | HOME |
| 16-31 | Reserved |

A bit is 1 while the corresponding button is held.

## Axis normalization

Stick axes are normalized to -1000..1000 after applying a configurable dead zone. Trigger axes are normalized to 0..1000. If Android does not expose a control, the bridge sends 0 and reports the missing control in its diagnostic screen.

## Reconnection and stale input

The Android bridge sends a complete STATE snapshot periodically (target 20 Hz) and immediately after a meaningful input change. Sequence numbers allow the Nokia client to ignore duplicate or out-of-order packets.

The Nokia client must mark the controller disconnected if no valid STATE or PING arrives for 2.5 seconds, and must clear all held buttons/axes on disconnect. This prevents stuck inputs after Bluetooth loss.

## Compatibility

The protocol deliberately contains only ASCII characters so the MIDP client can parse it without a JSON library. Future incompatible changes require a protocol version increment.
