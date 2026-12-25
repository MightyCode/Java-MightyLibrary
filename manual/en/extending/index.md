# Extending

How to replace or extend a part of the engine when the ready-made implementations are not enough: extend a base
class, then inject your implementation in place of the default one.

This section will describe each extension point: what it is for, what you may change, what your code must still call.
It will also show how a project adds its own resources, commands and services.

Already described in the guides:

- [Write your own light](../guides/lighting-2d.md#write-your-own-light): a subclass of `Light2D` with its own shader,
  stopped by the occluders like the lights of the engine.
- [Write your own occluder](../guides/lighting-2d.md#write-your-own-occluder): any shape drawn into the occlusion
  image of the lighting.
- [Write your own full screen effect](../guides/screen-effects.md#write-your-own-effect): a subclass of `ScreenEffect2D`
  with its own shader, faded by the presets like the effects of the engine.
- [Put an object around a service](../guides/sounds.md#listen-to-every-sound): see or change the calls of a service of
  the engine while it goes on working, shown with the captions of the sounds; the same for every service.
- [Add a file format of sound](../guides/sounds.md#add-a-file-format): a decoder given to the loader of the sounds.
- [Write your own sound output](../guides/sounds.md#write-your-own-output): a device under the sound service, that keeps
  its rules.
- [Replace the music service](../guides/music.md#replace-the-music-service): a service of your own in the place of one of
  the engine.
