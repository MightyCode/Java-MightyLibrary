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
