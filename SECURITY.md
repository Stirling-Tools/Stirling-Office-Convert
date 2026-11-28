# Security Policy

## Supported versions

Security fixes go into the latest release. Please upgrade to the newest version before reporting.

## Reporting a vulnerability

Please do not open a public issue for security problems.

Email **security@stirlingpdf.com** with:

- a description of the problem and its impact
- the Stirling Office Convert version and the API or CLI call used
- a sample document or steps that reproduce it, if you can share one

We aim to acknowledge reports within 3 working days and to ship a fix or mitigation for confirmed issues as quickly as their severity requires. We will credit you in the release notes unless you ask us not to.

## Verifying releases

Release assets and Maven artifacts are signed with the release key `92EC B0BE E036 2253 69E3 7458 A702 5D27 7973 18D4` (on keys.openpgp.org and keyserver.ubuntu.com):

```sh
gpg --keyserver keys.openpgp.org --recv-keys 92ECB0BEE036225369E37458A7025D27797318D4
gpg --verify stirling-office-convert-cli.jar.asc stirling-office-convert-cli.jar
```

## Scope

Stirling Office Convert parses untrusted PDF and Office files. Crashes, hangs, excessive memory use, file or network access, or code execution triggered by a crafted document are all in scope.
