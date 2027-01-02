# Guides

How to do a precise task with what the engine already provides: you know what you want, a guide shows the way.

This section will hold one guide per task, for example: load and draw a texture, draw a tile map, show text, build a
menu, read an action from the keyboard or a gamepad, save the data of the player, test a scene with the test kit.

- [Pixel-perfect display](pixel-perfect-display.md): draw a pixel art game scaled by a whole factor, count the world
  in tiles, keep the camera on the pixel.
- [Arcade physics](arcade-physics.md): move a player, crates and platforms pixel by pixel in a world of tiles.
- [Tiled maps](tiled-maps.md): read the rooms drawn in Tiled, draw sprites between their layers, collide with their tiles.
- [Worlds of maps](map-world.md): place the rooms in a world of Tiled, keep the current room and its neighbours
  loaded, fade the screen at each change of room.
- [Entities](entities.md): make the things of a room from its Tiled objects, let them talk by signals, keep what a room
  remembers.
- [Entity scripts](entity-scripts.md): drive the entities of a map with Lua scripts named by the map, without a Java
  class.
- [2D lighting and shadows](lighting-2d.md): light a dark room with torches, let the walls stop their light, write a
  light or an occluder of your own.
- [Particles](particles.md): play rain, smoke, sparks and explosions from files or from the code, let them hit the walls,
  leave marks on the ground.
- [Scrolling backgrounds](scrolling-backgrounds.md): repeat a ground or a sky without a seam, make it scroll, keep the
  marks on it.
- [Gauges](gauges.md): show a life bar, an icon that recharges around its center, a loss that leaves late.
- [Cutout zones](cutout-zones.md): open a wall around an object, the same pixels drawn, solid and in the shadows.
- [Full screen effects](screen-effects.md): grade the image, darken its edges, flash, blur, fade from one ambiance to
  another, write an effect of your own.
- [Combat](combat.md): hit and be hit with boxes, once per blow, with a knockback, an invincibility and a hit stop,
  in Java or in Lua.
- [Animations](animations.md): play the clips of a character exported from Aseprite, hear the events of their frames,
  read the boxes of a sword in the world, choose the clip with a state machine.
- [Sounds](sounds.md): play sounds everywhere or from a place of the world, set their volumes, make them never sound
  alike, caption them, add a file format or an output.
- [Music](music.md): one music from a scene to the next, its layers that follow the game, its beat.
- [The time of the game](game-time.md): pause the game under its menu, stop it on a hit, slow it down, pause a world
  alone.
- [Later: actions, sequences and phases](scheduling.md): call something in two seconds, chain the steps of a title, cut
  a scene into phases, wait between two shots.
- [Random draws](random.md): draw the loot of a chest, replay a run from its seed, save in the middle of it, test it.
- [Replays](replays.md): play a bug again tick for tick, keep the run of a crash, find what differs, make it a test.
- [Follow camera](follow-camera.md): follow the player, smoothed and bounded to the room, without trembling.
- [Saves of a game](saves.md): play, write and list the games of a player, convert those of an older version, keep what a
  mod taken out left.
- [Options of the player](player-options.md): the volumes, the subtitles, the difficulty: declared once, kept from a run
  to the next, given back their defaults.
- [Keys and buttons of the player](player-controls.md): let the player change the inputs of the actions, say which ones
  may share a key, show the right one in your texts.
- [Achievements](achievements.md): declare them, count towards them, unlock them in the case you describe, show the
  notice and the list.
- [Tweak values in game](tweak-values.md): change the fixed values of your game while it runs, and keep the ones you
  found.
- [Units of the world](world-units.md): count the world in tiles, size images, texts and SVG drawings in pixels, give an
  HD image its own pixels per unit.
- [SVG drawings](svg-drawings.md): draw the icons made in Inkscape or Figma, in vector or through an image, change
  their elements by id, play the animations of the file.
- [SVG buttons](svg-buttons.md): draw buttons from the states of one SVG file, in nine-slice at any size.
- [Text menus](text-menus.md): a title screen or a pause menu, chosen with the keys, a gamepad or the mouse, its
  entries disabled or hidden, its sounds, a menu per player.
- [Screens over a scene](screens.md): a pause in one line, a confirmation over it, an inventory, screens a mod can
  replace.
- [Gamepads](gamepads.md): read the pads of your players, show the right button, make them rumble, aim with the
  gyroscope.
- [Several players on one screen](local-multiplayer.md): share a keyboard or take a pad each with one set of actions,
  join by a button, pause when a pad is lost.
- [Hold a button, nobody playing](hold-and-idle.md): hold to confirm with a gauge, go back to the title when nobody
  touches anything.
- [From the menu to the result](menu-to-result.md): a whole small game in one scene, its menus, a strength given by a
  key held, the same game played again.
- [Show the game on Discord](discord-presence.md): what the player is doing, on their Discord profile, and their
  choice to turn it off.
