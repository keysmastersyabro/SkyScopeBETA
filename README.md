# SkyScope

Open-source Minecraft client for SkyScope, built for **Minecraft 26.3 / Fabric**.

[**Download SkyScope 4.1.0**](https://github.com/keysmastersyabro/SkyScopeBETA/releases/download/v4.1.0-mc26.3/skyscope-4.1.0+mc26.3.jar) · [Commands](COMMANDS.md)

## Features

- One window for everything (**Right Shift**): flips, profit, filters, item lists, alerts, HUD, buying and account.
- Prices under every item: lowest BIN, median sale, sales a day, bazaar prices, and what you paid. Pets, books, runes, stars and recombobulators are told apart.
- Coloured chat cards with **[OPEN]**, **[COPY]** and **[X]** (hide the item), pop-ups, and a different colour and sound per profit level. Your own buys and sales show the profit.
- A HUD you can move and resize: next flips, profit this session, purse, your listings, and the time to the next flips.
- Profit tracking from your own chat messages: what you bought, what it sold for, and the profit after fees.
- Filters for profit, return, price, sales and more, with item block and allow lists that sync with your account.
- A price helper beside the auction screens that shows the expected price and copies it. It never fills in or clicks anything.
- Optional Quick Buy and Auto Buy, both off until you turn them on.

Flip discovery and pricing run on SkyScope's servers. This repository contains the Minecraft client, its tests and build files. It does not contain the server's discovery or valuation implementation. Client-side ranking only sorts opportunities already received from the service.

## Install

1. Use **Minecraft 26.3**, **Fabric Loader 0.20.1+**, **Fabric API** and **Java 25+**. Fabric API **0.167.0+26.3** is the tested version.
2. Download `skyscope-4.1.0+mc26.3.jar` and put it in your Minecraft `mods` folder. Remove any older SkyScope JAR first; install only one SkyScope JAR.
3. Sign in at [skyscope.dev](https://skyscope.dev) and generate a Minecraft linking code.
4. Run `/skyscope link <code>` in Minecraft.
5. Press **Right Shift** to open SkyScope, **B** for the flip list, **N** to open the next flip or **J** for the newest. `/skyscope help` lists the commands.

Quick Buy and Auto Buy are off on a fresh install. Auto Buy pauses if it cannot verify the auction identity, item and exact price; you can inspect and buy manually instead. Existing settings remain in `config/skyscope-public/` for compatibility with the previous release; the mod is named SkyScope.

## Instant median alerts

Use `/skyscope instantmedian on` to enable this optional mode, or `/skyscope instantmedian off` to disable it. It is OFF by default; the Buying page also has a toggle.

Listings with a buy price **below 100,000 coins** and a seven-day **item-ID median above 3,000,000 coins** can appear before pricing finishes. The alert shows **profit pending**. Item-ID medians pool variants and are not build-specific resale targets.

If **Auto Buy is also ON**, these alerts can start an immediate purchase **before profit is confirmed**. Current purchase limits, blacklist and auction verification still apply. Later pricing updates show the calculated target/profit or a rejection/unresolved reason; they do not themselves create another purchase intent. Pricing may be unresolved if the auction becomes terminal first.

Alerts require an online connection. Results are tracked for up to 180 seconds. Normal validated flips retain their usual filters and purchase controls.

## Hypixel API key (optional)

Open **Hypixel API key** on the Account page, or run `/skyscope apikey`, and paste your own Hypixel developer key. SkyScope then uses it to look up sellers you see in the auction browser and sends only the new auction IDs to SkyScope, so the resulting flips reach every player. The key is stored encrypted on your computer, shown masked, never logged, and sent only to Hypixel. It uses at most 60% of the key's rate limit and pauses if Hypixel rejects the key; the screen has a **Validate** button. Reports need a linked account.

## Next flips

The HUD counts down to the next flips. A chat message 10 seconds before them is available too: turn it on with `/skyscope countdown on`. `/skyscope next` and the **N** key open the best flip you have not opened yet.

## Build from source

Install a Java 25 JDK, clone this repository and run:

```sh
git clone https://github.com/keysmastersyabro/SkyScopeBETA.git
cd SkyScopeBETA
./gradlew --no-daemon build
```

On Windows, use `gradlew.bat --no-daemon build`. The first build downloads Gradle, Minecraft, Fabric and test dependencies; later cached builds can use `--offline`.

The installable JAR is `build/libs/skyscope-4.1.0+mc26.3.jar`. The `-sources.jar` contains source, not an installable mod. `./gradlew test` runs the client tests. The build verifies the explicit client source list and packaged files and writes a SHA-256 checksum beside the JAR.

## Data and permissions

Each user links their own account. No credentials or local configuration are included. The client sends account-linking/profile requests, normal feed subscriptions and receipt/display acknowledgements to SkyScope's approved TLS endpoints. General chat, inventory and competitor alerts are not uploaded by this client. Purchase-related chat is handled locally when using the buy controls. Estimated profit is not verified resale profit.

## License

[MIT](LICENSE). This license covers the client source distributed in this repository.
