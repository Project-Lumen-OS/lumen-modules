# Security policy

## Reporting a problem

Please do not open a public issue for a security problem. Use GitHub's private report instead:
**Security → Report a vulnerability** on this repository (or https://github.com/Project-Lumen-OS/lumen-modules/security/advisories/new).
Write what you found, which module and version, and how to reproduce it. You get an answer within a few days.

Things we want to hear about:

- a module that reaches the projector outside Lumen Core (direct HAL, system settings, root) or past Core's limits,
- a module that listens on the network without the user turning it on, or that is reachable without pairing,
- anything that sends data off the projector that the module page does not say it sends,
- a way to make the Lumen Store install a module that the owner did not sign.

## How modules are trusted

- Projectors install only modules from the signed Lumen Store catalog, signed with the Lumen module key. That key
  stays on a computer that is only for signing; it is not in this repository and not in CI. CI builds unsigned APKs only.
- Every module talks to the projector only through Lumen Core ([LUMEN_CORE_API.md](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/architecture/LUMEN_CORE_API.md)). Core checks
  the caller's signature on every call, owns the hardware access and the safety limits, and puts everything back
  when a module stops or dies.
- Pull requests are reviewed by the owner before they are merged and before any release is signed.

## Supported versions

Only the newest release of each module in the Lumen Store gets fixes.
