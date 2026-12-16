# Concepts

How the engine works, and why it works that way. These pages explain; they do not walk you through a task.

This section will describe the parts of the engine and how they fit together: the engine and its main loop, scenes
and their life cycle, resources and their sources, rendering, input, time, the debug console. Each page says what a
part does, the choices behind it, and where you can plug in your own code.

- [Scene life cycle](scene-life-cycle.md): the order in which the engine calls a scene, and which method releases
  what each one creates, even when the scene is left while it loads.
