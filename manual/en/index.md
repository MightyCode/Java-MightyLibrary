---
title: Home
---

# MightyLibrary

MightyLibrary is a Java 11 library for making games and interactive software. It opens windows, runs scenes, loads
resources in the background, draws in 2D (sprites, tile maps, text, vector shapes, user interface), reads the
keyboard, the mouse and gamepads, plays sounds, and comes with a debug console. It is built on LWJGL (OpenGL 3.3,
GLFW, OpenAL).

2D comes first. 3D rendering exists (meshes, models, lights) but grows more slowly.

!!! note "Work in progress"
    This manual is being written. Each section below says what it will contain.

## How the engine is built

The engine offers three things together:

- **Simple base classes**, with no assumption about a particular game. You extend them to do what you want.
- **Ready-made implementations** of these classes for the common cases. You use them as they are, or reuse a part
  of them.
- **Injection**: you give the engine your own implementation in place of the default one.

So you have two ways to work. Use the classes that are already implemented: a few lines open a window, draw and read
an input, and the defaults are enough. Or, to go further, extend the base classes and inject your own
implementations. The door stays open to replacing almost everything.

## A first scene

A scene is what the engine runs and draws. You extend [[api:Scene]]: `launch` creates what the scene shows once its
resources are loaded, `update` moves it at each tick, `display` draws it at each frame. This one turns a square:

[[example:HelloScene2D#scene]]

Your game starts it with [[api:EngineConfig#setStartScene]]; [Getting started](getting-started/index.md) walks you
through a whole game.

## Where to go

| You want to…                                          | Read                                         |
|-------------------------------------------------------|----------------------------------------------|
| make your first game with the library                 | [Getting started](getting-started/index.md)  |
| understand how the engine works, and why              | [Concepts](concepts/index.md)                |
| do a precise task                                     | [Guides](guides/index.md)                    |
| replace or extend a part of the engine                | [Extending](extending/index.md)              |
| copy a short solution to a common problem             | [Recipes](recipes/index.md)                  |
| look up a class, a command or a scene of the demo     | [Reference](reference/index.md)              |
