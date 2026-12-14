# Folio name and logo

This page explains how the name "Folio" and the Folio logo identify official builds, and what we ask of people who publish their own versions. It is a request about identification, not a licence and not a restriction on the software.

## Your rights under the GPL come first

Folio's source code is licensed under the GNU General Public License, version 3 only (`GPL-3.0-only`, see [LICENSE](LICENSE)). Nothing on this page limits, conditions or takes away any right that the GPL grants you. You may run, study, modify and share Folio, and convey modified or unmodified versions, exactly as the GPL allows.

In particular, this page is not an "additional restriction" in the sense of GPLv3 section 7, and it adds no further terms to the code, the build files or any other file distributed under the GPL. If anything here appeared to conflict with the GPL, the GPL prevails. This page also does not change the licence of any file in the repository, including the artwork under `branding/` and `assets/`.

"Folio" and the Folio logo are not registered trademarks. This page describes how the project uses them and the courtesy it asks of others, under whatever rights the law gives to the names and marks people use for their work.

## Official builds

An official Folio build is one that:

- is published as a release of [github.com/Bruno0416/folio](https://github.com/Bruno0416/folio/releases), and
- is signed with the official Folio certificate, whose SHA-256 fingerprint is

  ```text
  A1:B2:A7:07:3F:67:D8:50:BB:42:91:9E:05:B4:25:1B:84:82:8D:25:A7:D7:80:E6:B3:76:01:8F:FA:32:12:C6
  ```

The README explains how to [check the certificate](README.md#signing-certificate) with `apksigner verify --print-certs`. Folio is not currently published on Google Play, F-Droid or any other store by the project.

## If you publish your own version

To avoid confusing users, we ask that a modified version, or a build you sign yourself, is not presented as Folio:

- Give it a different name and a different launcher icon.
- Use a different application ID than `dev.folio.notes`. Android cannot update one app with another signed by a different key, so a shared ID would only lead to failed updates.
- Do not suggest that the Folio project or its developer made, endorses or supports your version.

You are welcome to say where your work comes from. Statements such as "based on Folio", "a fork of Folio" or "compatible with Folio" are fine, and keeping the existing copyright notices is required by the GPL anyway.

Unmodified copies of an official release may be shared under the name Folio, as long as they are not altered or re-signed.

## Other uses

You may use the name and the unmodified logo to refer to Folio, for example in articles, reviews, tutorials, presentations or a list of apps, without asking. Please follow the [brand guidelines](docs/design/brand-guidelines.md) so the mark is not distorted or recoloured.

Third-party names and marks, such as Android, Material Design, Jetpack Compose and Fluent UI System Icons, belong to their owners. Their use in Folio does not imply endorsement.

## Contact

Questions about this page can go to an issue on [github.com/Bruno0416/folio](https://github.com/Bruno0416/folio/issues) or to the maintainer through [github.com/Bruno0416](https://github.com/Bruno0416).
