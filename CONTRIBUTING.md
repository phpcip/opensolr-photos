# Contributing to Opensolr Photos

Bug reports, fixes, features and documentation are all welcome.

**Become a contributor:** to join Opensolr Photos, or any other Opensolr open source project, write to
[support@opensolr.com](mailto:support@opensolr.com?subject=Contributor%20request%3A%20Opensolr%20Photos).
Tell us who you are, which project, and what you would like to work on. Issues and pull requests on GitHub
are open to everyone without asking first.

## How a change gets in

1. **Open an issue** describing the bug or the idea, so nobody does the same work twice.
2. **Fork the repository and create a branch** for that one change.
3. **Make the change** following the conventions below, and build it (`./gradlew assembleDebug`) with no new
   warnings.
4. **Try it on a real phone**: sign in, sync, search, and whatever your change touches.
5. **Update the documentation** in `docs/` in the same pull request when behaviour changes. It says how to use the app,
   in plain words.
6. **Open a pull request** saying what changed, why, and how you checked it.

## Conventions

- Kotlin official style, 4-space indentation.
- Documentation comments only: every class and function has a KDoc comment saying what it does and why; no
  comments inside function bodies.
- Screens never talk to the network, and the network code never touches the screens.
- No new dependency without a reason in the pull request, and never one that sends data anywhere.
- The design stays flat: 2 dp corners, one accent colour, hairlines instead of shadows, no text smaller than 14.

## Security rules every change keeps

- What the user types is never pasted into a query, only passed as a bound parameter.
- Secrets are always stored encrypted, never logged, never put in a URL.
- HTTPS only; no redirects followed on credentialed calls.
- No analytics, advertising, tracking or crash-reporting code.
- Nothing the owner adds (names, tags, places, wording) is written into a photo file; a file changes only in the app's
  editor, when the owner chooses to overwrite it. A photo is deleted only when the owner asks, after the app's own
  warning.
- What is sent to Opensolr, when and what for, is written in [privacy and security](docs/privacy-and-security.md) and in
  the app's own texts, in all its languages. A change of what is sent changes them in the same pull request.
- Vulnerabilities are reported privately as described in [SECURITY.md](SECURITY.md).
