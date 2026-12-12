# Read this first: how ideas work

The Ideas section is where you can suggest phone apps and patches, and vote on what other people have suggested. Post an app that is not supported yet in [Apps](https://github.com/semicoloncolonel/mobile-enhancement-patches/discussions/categories/apps), and a new patch or a request for patch support for another version of a supported app in [Patches](https://github.com/semicoloncolonel/mobile-enhancement-patches/discussions/categories/patches). Android TV ideas go to the [TV patch source's discussions](https://github.com/semicoloncolonel/tv-stream-patches/discussions).

## How to suggest and vote

1. Search the ideas first. If your idea is already here, upvote it with the arrow on the first post. A comment that says only "+1" does not count as a vote.
2. If it is not here, post it with the form. One app or patch per post, so each idea gets its own votes.
3. If you can add something new, such as a screenshot, a newer version, or a project that already patches the app, add it as a comment.

## How I decide

Votes tell me what people want most, but they are not the only thing I weigh. I also look at whether the app can be patched at all, whether I can install and test it myself, and how much work the patch would take. A popular idea can still wait, and a small idea with few votes can still ship.

When I start work on an idea, I turn it into an issue and link it here. The issue then tracks the work through testing and release.

## What the labels mean

| Label | Meaning |
|-------|---------|
| `status: planned` | I plan to work on it. |
| `status: in development` | I am working on it, and the linked issue tracks it. |
| `resolution: released` | It is in a release. |
| `resolution: duplicate` | Someone posted it first. Vote on the original instead. |
| `resolution: not patchable` | The app blocks patched copies, for example with Play Integrity or App Check. |
| `resolution: out of scope` | It is outside what the project does. See the next section. |

## Out of scope

- **Paywalls and premium features.** I do not take requests to bypass a paywall or unlock premium features. In almost every app, the server decides what you have paid for, so a patch on the phone cannot change it. A few apps make that decision on the phone itself. For those, I found and tested the patch myself and ship it off by default, and [What the patches do](https://github.com/semicoloncolonel/mobile-enhancement-patches/blob/main/docs/patches.md) lists them.
- **Accepting terms for you.** A patch can decline tracking and consent prompts, but it will not accept a terms of service or license agreement on your behalf.
- **Android TV apps.** These go to the TV patch source.
- **Bug reports.** A problem with a patch that already exists goes in an [issue](https://github.com/semicoloncolonel/mobile-enhancement-patches/issues/new/choose).

## Apps and patches that cannot be done right now

These come up often. Each one has a reason it cannot be patched today, and I will update this list if that changes.

| App | Idea | Why |
|-----|------|-----|
| Roku | Any patch | The app requires Google's Play Integrity check, which a patched app cannot pass. |
| Netflix | Removing ads | The ads are not removable with the methods available today. |
| HBO Max | Hiding premium upsells | The upsells come from HBO Max's server, and the app has no clean place to remove them. |
| CGTN | Any patch | CGTN's app hardening rejects any re-signed build, so a patched copy cannot launch. |
| Moviebase | The Activity and Members tabs | Moviebase's community server requires the Play Integrity check. |

Some apps can be patched but carry a risk to your account. Dating apps such as Bumble and Hinge, and some finance apps, can ban an account that signs in with a re-signed app. [Known issues](https://github.com/semicoloncolonel/mobile-enhancement-patches/blob/main/docs/known-issues.md) lists those apps.
