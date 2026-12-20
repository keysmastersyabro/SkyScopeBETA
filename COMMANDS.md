# SkyScope commands

Every command starts with `/skyscope`. `<code>`, `<uuid>` and `<item>` are values you supply.

| Command | Function |
|---|---|
| `/skyscope` | Open SkyScope |
| `/skyscope help` | List all commands |
| `/skyscope status` | Show linked-account and feed status |
| `/skyscope link <code>` | Link using your website account code |
| `/skyscope sync` | Refresh your account filters |
| `/skyscope reconnect` | Reconnect your account feed |
| `/skyscope flip` | Open the flip browser |
| `/skyscope filters` | Edit your filters |
| `/skyscope next` | Open the next queued flip |
| `/skyscope last` | Open the newest flip |
| `/skyscope copy` | Copy the command of the newest flip |
| `/skyscope hide <uuid>` | Block the item of this auction |
| `/skyscope profit` | Show your session profit |
| `/skyscope profit list` | Open the profit page |
| `/skyscope profit reset` | Start a new profit session |
| `/skyscope hud` | Move or resize the HUD |
| `/skyscope hud on` | Show the HUD panels |
| `/skyscope hud off` | Hide the HUD panels |
| `/skyscope sounds` | Sound alerts status |
| `/skyscope sounds on` | Sound alerts on |
| `/skyscope sounds off` | Sound alerts off |
| `/skyscope sounds test` | Play the sound of a great flip |
| `/skyscope countdown on` | Chat line 10 seconds before new flips |
| `/skyscope countdown off` | No chat line before new flips |
| `/skyscope prices on` | Show market prices under items |
| `/skyscope prices off` | No market prices under items |
| `/skyscope alerts` | Open the alert settings |
| `/skyscope apikey` | Open the Hypixel API key screen |
| `/skyscope pause` | Pause new flip alerts |
| `/skyscope resume` | Resume flip alerts |
| `/skyscope clear` | Clear the current flip queue |
| `/skyscope queue` | List queued flips |
| `/skyscope session` | Show session counts and estimated profits |
| `/skyscope why` | Show recent server rejection reasons |
| `/skyscope dismiss <uuid>` | Remove a queued auction |
| `/skyscope blacklist list` | Show excluded items |
| `/skyscope blacklist add <item>` | Exclude an item name or item ID |
| `/skyscope blacklist remove <item>` | Remove an exclusion |
| `/skyscope blacklist clear` | Clear all item exclusions |
| `/skyscope whitelist list` | Show the only-these items |
| `/skyscope whitelist add <item>` | Only show flips with this item |
| `/skyscope whitelist remove <item>` | Take an item off the only-these list |
| `/skyscope whitelist clear` | Allow all items again |
| `/skyscope reset` | Reset your filters to defaults |
| `/skyscope quickbuy` | Quick Buy overlay status |
| `/skyscope quickbuy status` | Quick Buy overlay status |
| `/skyscope quickbuy on` | Quick Buy overlay on |
| `/skyscope quickbuy off` | Quick Buy overlay off |
| `/skyscope autobuy` | Automatic buying status |
| `/skyscope autobuy status` | Automatic buying status |
| `/skyscope autobuy on` | Automatic buying on |
| `/skyscope autobuy off` | Automatic buying off |
| `/skyscope chat` | Chat alerts status |
| `/skyscope chat status` | Chat alerts status |
| `/skyscope chat on` | Chat alerts on |
| `/skyscope chat off` | Chat alerts off |
| `/skyscope chat mini` | One chat line per flip |
| `/skyscope chat compact` | Set chat layout to compact |
| `/skyscope chat detailed` | Set chat layout to detailed |
| `/skyscope chat fees on` | Show or hide fees in chat alerts |
| `/skyscope chat fees off` | Show or hide fees in chat alerts |
| `/skyscope chat evidence on` | Show or hide evidence in chat alerts |
| `/skyscope chat evidence off` | Show or hide evidence in chat alerts |
| `/skyscope chat selltime on` | Show or hide selltime in chat alerts |
| `/skyscope chat selltime off` | Show or hide selltime in chat alerts |
| `/skyscope chat uuid on` | Show or hide uuid in chat alerts |
| `/skyscope chat uuid off` | Show or hide uuid in chat alerts |
| `/skyscope chat category on` | Show or hide category in chat alerts |
| `/skyscope chat category off` | Show or hide category in chat alerts |
| `/skyscope chat rarity on` | Show or hide rarity in chat alerts |
| `/skyscope chat rarity off` | Show or hide rarity in chat alerts |
| `/skyscope sort quality` | Sort queued flips by quality |
| `/skyscope sort profit` | Sort queued flips by profit |
| `/skyscope sort roi` | Sort queued flips by roi |
| `/skyscope sort fastest` | Sort queued flips by fastest |
| `/skyscope sort safe` | Sort queued flips by safe |
| `/skyscope sort newest` | Sort queued flips by newest |
| `/skyscope ranking balanced` | Apply balanced ranking weights |
| `/skyscope ranking profit` | Apply profit ranking weights |
| `/skyscope ranking liquid` | Apply liquid ranking weights |
| `/skyscope ranking safe` | Apply safe ranking weights |
| `/skyscope preset beginner` | Apply beginner filter preset |
| `/skyscope preset balanced` | Apply balanced filter preset |
| `/skyscope preset aggressive` | Apply aggressive filter preset |

Right Shift: open SkyScope. B: flip list. N: open the next flip. J: open the newest flip. Copy, hide and pause have no key yet. All keys can be changed in Minecraft Controls.

Use `/skyscope instantmedian on` or `/skyscope instantmedian off` (default OFF). With this option enabled, listings below 100,000 coins whose seven-day **item-ID median** exceeds 3,000,000 coins appear before pricing finishes. Variants are pooled in that reference; it is not a resale target. The initial notification shows profit pending and can trigger immediate Auto Buy when your Auto Buy toggle is ON, before pricing confirms profit. A later update shows canonical pricing or its rejection/unresolved reason. Only online delivery is supported, with a 180-second result-tracking window. Ordinary validated flips retain normal filters and purchase controls.
