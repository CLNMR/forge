# Modern desktop UI and UI automation

This branch restyles the desktop client and adds a small automation server that lets scripts
drive the UI and take screenshots.

## Modern UI

The look is defined in one place, `forge-gui-desktop/src/main/java/forge/toolbox/ModernTheme.java`:

- **Palette**: near-black background, slate surfaces, hairline borders, off-white text,
  a warm gold accent for the one thing that matters (current phase, primary action,
  selection rail) and a cool blue for selection and focus.
- **Type**: Inter (bundled under `src/main/resources/forge/fonts`, SIL Open Font License),
  with real SemiBold glyphs for bold text. Italic UI text is set upright.
- **Painters** shared by every component: buttons (normal, hover, pressed, selected, disabled,
  primary), cards, field borders, checkbox and radio icons, chevrons.

The theme maps the classic skin colour slots (`CLR_THEME`, `CLR_TEXT`, ...) onto this palette,
so skins still supply icons and images while the chrome stays consistent.

What changed visually: navigation bar with underline tabs, Home sidebar with a gold selection
rail and collapsible groups, page titles with an accent underline, flat panels, rounded fields
and combo boxes, gold Start and OK buttons, thin scrollbars, taller list and table rows,
panel tabs in every docked layout, the phase strip, life totals, the dock, the prompt, stack
entries, dialogs, menus, tooltips and the end-of-game card.

### Motion

`toolbox/ModernFx.java` is a small animation engine: one 60 fps Swing timer runs tweens and keeps
pulsing components repainting, and stops when nothing moves.

- Hover: battlefield tiles lift with a shadow; hand cards rise into a large readable preview and
  permanents and stack entries open the full card beside them (`view/arcane/ModernCardZoom.java`),
  so the modern layout has no Card Picture panel: the right column holds stack and log, the dock and the prompt.
- Playable cards and activatable permanents breathe in cyan (needs *Show actionable highlights*
  in Preferences, which feeds Forge's list of playable cards).
- Permanents pop in when they arrive, tapping and untapping turn smoothly, attackers step
  towards the defender, damage flashes red with a floating number, life changes float off the
  portrait with a green or red flash, and each new turn is announced with a banner across the
  board (`screens/match/ModernTurnBanner.java`).
- Cards fly between zones (`screens/match/CardMotion.java`): from the hand to the stack, from the
  stack onto the battlefield, lands straight from the hand, and permanents off the battlefield to
  their owner's graveyard, exile or library counter. Cards from a hand you can't see fly out of
  its counter. After each batch of GUI updates CardMotion records where every visible card is and
  flies the ones whose zone changed; the real panel stays hidden until its copy lands.
- A played card (a land, or a spell on its way to the stack, from any player) first flies to the
  middle of the board and is shown there in full for a second, then flies on. Several plays queue
  up there; with a long queue the hold shortens, and past 2.5 s cards go straight to their zone.
  Flights repaint only the area they cover, and card pictures are pre-scaled with rounded corners
  (`toolbox/RoundedImages.java`) so drawing them stays on the GPU.
- Auto-pass (dock button, or Game menu) waits `YIELD_AUTO_PASS_DELAY_MS` (default 1000 ms, in the
  yield settings) before passing when you have nothing to do, so you can see what happened.
- When combat damage is dealt, each attacker and its blockers charge and meet halfway, in the
  attacker's column (blockers side by side); unblocked attackers run up to the player or
  planeswalker they attack, lined up next to each other. The engine announces the blows first
  (`GameEventCombatDamage`) and the game waits until they collide. Once the damage is dealt
  (`GameEventCombatDamageDealt`, before state-based actions) a red badge shows how much each card
  and player took (summed from the damage events, so prevention counts), with the creatures held
  together for 2 s while the game waits; then the survivors go back and the dead leave for the
  graveyard from where they fought. Combat arrows are hidden while the creatures are away.
  `-Dforge.motionSlow=5` plays all of this five times slower, for checking it frame by frame.
- The OK button breathes and catches a light sweep while it waits for you; the board sits on a
  lit floor with a faint duelling circle.

### Battlefield

- Permanents are drawn as square **art tiles** (`view/arcane/ModernCardTile.java`): the illustration cropped
  from the card scan, a slim name plate, a power/toughness badge (green when buffed, red when
  reduced or damaged; gold loyalty and red defense badges), keyword icons, counter chips and
  attack/block/summoning-sick markers. Glows replace the solid frames: white hover, gold for
  choices, orange for attackers, purple for chosen cards. The full card is in the Card Picture panel.
- **Hand** cards are full scans in one centred row as tall as the hand area allows; they overlap
  rather than shrink. Text overlays only appear when a scan is missing.
- **Board layout**: the match uses `res/defaults/match_modern_v3.xml` (saved separately as
  `match_modern_v3.xml` in the user preferences, so the classic layout stays untouched). The right
  column shows the stack (tabbed with combat) above the log (tabbed with dependencies), so both are
  visible at once. With more than two players every opponent gets a column across the top. Both fields
  and the hand form one open board without captions or panel fills, and a gold seam marks where
  the two sides meet. Each field has a slim strip on its outer edge: a round portrait with the
  life total in the middle (top for the opponent, bottom for you; the ring turns gold when the
  player can be targeted and red once chosen), card-count chips in the outer corner (zones that
  are usually empty and floating mana only appear when they hold something) and the phase steps.
- **Arrows** are slim curved beams with a glow and a shadow: blue for targeting, orange for
  attacks, red for blocks. They start at the centre of a tile and end at the centre of a portrait. Once an attacker
  is blocked, its arrow leaves the defending player and points at its blocker(s) in red.

### Quest screens

`screens/home/quest/ModernQuestUi.java` holds the store-like building blocks for quest mode:

- **Duels and Challenges** are hub pages: a top bar with rank, progress to the next rank,
  currencies (credits, life, record, streak, world) and hints (current deck, which jumps to Quest
  Decks when clicked; next challenge), a grid of opponent tiles and a right column with Spell
  Shop, Bazaar, Travel and Unlock tiles and the match options, then a large Start button.
- **Opponent tiles** show art from the opponent deck's signature card (rarest legendary
  creature or planeswalker), a difficulty badge, the deck's colours and its description;
  challenge tiles add reward chips (credits, cards, AI life). Tiles size themselves to the window.
- **Draft tournaments** use tiles with art from the event's set and an entry-fee chip.
- **Bazaar**: merchants as a side rail, items as product cards with a spotlit icon and a gold
  price button that says what is missing when you cannot afford it.
- **Spell Shop** (`screens/queststore/`) is a store screen of its own: categories on the left
  (packs, boxes and bundles, decks, singles, with counts), products as tiles (foil booster
  wrappers with the set's art, 3D boxes, deck boxes, card scans) and gold price buttons.
  Buying runs through `QuestSpellShop.buy`, so prices and confirmations are unchanged; a bought
  pack opens in `ModernPackOpening`, where the cards turn over one by one (rarest last, with a
  flare; Space reveals all). *Sell cards* opens the classic two-table shop.
- **Start Quest**: difficulties as tiles with their starting credits and cards, the other options
  in two cards, and a large Embark button. Quest Decks, Load and Preferences get the same page head.

Start Forge with `-Dforge.classicui=true` to get the original skin-driven look.

## Automation server

Start the desktop app with `-Dforge.automation.port=7357` (or set `FORGE_AUTOMATION_PORT`).
The server listens on `127.0.0.1` only and answers plain text. `tools/forgectl` wraps it:

```sh
tools/forgectl windows                          # showing windows; window=N picks one
tools/forgectl tree depth=20                    # component tree with text and bounds
tools/forgectl screenshot out=/tmp/home.png     # main window plus open dialogs (.bmp/.jpg and wait=0 for fast frame capture)
tools/forgectl screenshot window=1 out=/tmp/dlg.png scale=0.8
tools/forgectl home doc=HOME_PUZZLE_SOLVE       # open a Home sub-screen (doc=? lists them)
tools/forgectl screen name=DECK_EDITOR_CONSTRUCTED
tools/forgectl select text="It's a Trap"        # select a list/table/combo row
tools/forgectl click text=Start                 # click a component by its text or tooltip
tools/forgectl click class=StartButton          # ... or by class (image buttons without text)
tools/forgectl cards name=Gryff                 # cards on screen: name, zone, centre x/y
tools/forgectl clickat x=525 y=495              # click at window coordinates (cards, avatars)
tools/forgectl key code=ESCAPE
tools/forgectl type text="Test Quest"
tools/forgectl size w=1600 h=1000
tools/forgectl help
```

Screenshots are painted off-screen, so they work with the window covered or on another space
and need no screen-recording permission. Actions that open a modal dialog return after two
seconds with a note, and the dialog can then be driven with `window=N`.

## Dev loop

```sh
mvn -pl forge-gui-desktop -am -DskipTests package     # once, for the dependency jar
cp forge-gui-desktop/target/*-jar-with-dependencies.jar ~/Developer/forge-devdata/deps.jar
tools/dev-restart.sh             # javac the desktop module (~6 s), restart, wait for the window
tools/shoot-home.sh /tmp/shots   # screenshot every Home sub-screen
tools/start-puzzle.sh "a Trap"   # start a puzzle and dismiss its intro
```

`tools/dev-run.sh` runs from `~/Developer/forge-devdata/run`, which links `res/` from the source
tree and has its own `forge.profile.properties`, so dev sessions never touch a real profile.
Pass JVM options through `FORGE_JAVA_OPTS`, for example `FORGE_JAVA_OPTS=-Dforge.classicui=true`.

## Mac app

`tools/make-mac-app.sh` wraps the jar Maven last built in `~/Applications/Forge.app`, so Forge
opens from Spotlight, Launchpad or the Dock. The bundle holds the jar and Forge's icon, links
`res/` to this checkout and starts the newest Java 17+ that `/usr/libexec/java_home` finds. It uses
the normal Forge profile, logs to `~/Library/Logs/Forge.log`, and its automation server listens on
port 7357. Run the script again after a build to swap in the new jar; `APP=/Applications/Forge.app`
puts the bundle elsewhere.
