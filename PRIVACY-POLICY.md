**Privacy Policy**

fatorius built the DuinoCoin Android Miner app as an open source app. It is provided by fatorius at no cost and is intended for use as is. It is not an official Duino-Coin app and is not affiliated with the Duino-Coin project.

This page explains what information the app handles, where it goes, and why.

**In short**

* I (the developer) do not receive any of your information. The app has no account with me, no analytics, no crash reporting and no ads.
* The app only talks to Duino-Coin's servers, because that is how mining works.
* What you type in the app stays on your phone.

**Information you enter**

To mine, you enter your Duino-Coin username and, optionally, your mining key. You also choose the number of mining threads, the mining intensity and the difficulty.

These settings are stored only on your phone, inside the app. They are deleted when you press "Stop mining" on the mining screen. If you have Android's backup turned on, they may be included in your phone's backup, like the data of other apps.

**Information sent to Duino-Coin**

While mining, the app connects to Duino-Coin's servers:

* It asks server.duinocoin.com which mining node to use.
* It connects to that node to receive mining jobs and send back results.

To do this, it sends the Duino-Coin servers:

* your Duino-Coin username and, if you entered one, your mining key;
* the difficulty you chose;
* your phone's model name (for example "Pixel 7"), so the miner can be identified in your Duino-Coin wallet;
* the app's name and version, and a random number used to group your mining threads in the wallet;
* mining results and your hashrate.

As with any internet connection, the servers also see your IP address.

This information is needed for mining and is handled by Duino-Coin, not by me. Please read Duino-Coin's privacy policy: [duinocoin.com/privacy](https://duinocoin.com/privacy).

**Security**

The request for a mining node uses an encrypted (HTTPS) connection. The connection to the mining node itself is not encrypted, because that is how the Duino-Coin mining protocol works. This means your username and mining key could be seen by someone who can watch your network traffic, for example on a public Wi-Fi network. Do not use a password from another service as your mining key.

**Permissions**

The app asks for these Android permissions:

* Internet: to connect to Duino-Coin's servers.
* Foreground service and notifications: to keep mining with the screen off and show that the miner is running.
* Wake lock: used by the mining service while it starts.

The app does not access your contacts, location, files, camera, microphone or advertising ID.

**Ads, analytics and cookies**

The app shows no ads. It contains no analytics or tracking code and does not use cookies.

**Children's Privacy**

The app is not directed at children under 13. I do not collect information from anyone, including children.

**Changes to This Privacy Policy**

I may update this Privacy Policy from time to time. Changes will be posted on this page.

This policy is effective as of 2026-12-16 (app version 1.2).

**Contact Us**

If you have any questions or suggestions about this Privacy Policy, contact me at hugo.souza0610@gmail.com.
