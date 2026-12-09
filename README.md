# HasFattohX

Unofficial Telegram client for Android, based on the official
[Telegram Android source](https://github.com/DrKLO/Telegram) (GPL-2.0).
HasFattohX is not affiliated with Telegram.

## How this repo works

- `UPSTREAM_COMMIT` — the exact DrKLO/Telegram commit we build on.
- `patches/` — our changes to existing upstream files, applied in order.
- `overlay/` — new files, copied over the upstream tree.
- `scripts/prepare.sh` — applies patches/overlay, sets API keys, package name
  (`uz.hasfattohx.app`) and app name.
- `.github/workflows/build.yml` — builds the APK on every push to `main`.
  Download it from the **Actions** tab → latest run → *Artifacts*.

## Required repository secrets

| Secret | Where to get it |
|---|---|
| `TELEGRAM_API_ID` | https://my.telegram.org → API development tools |
| `TELEGRAM_API_HASH` | same page |

## License

GPL-2.0, same as upstream. See `LICENSE`.
