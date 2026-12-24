# Scene life cycle

A scene is one screen of your game: a menu, a level, a map. The engine calls the methods of your [[api:Scene]] in a
fixed order, from the moment you ask for it to the moment you leave it. Each method has one job, and each thing the
scene creates is released by the method that matches the one that created it. Follow this order and a scene never
leaks, even when the player leaves it before it finishes loading.

## The order of the calls

```text
new MyScene()            in the code that asks for the scene
getInvolvedBatch()       the batches the scene needs (args() is known)
init(args)               ┐
   ... loading ...       │ the loading scene is displayed
launch(args)             ┘
update(), postUpdate()   at each tick    ┐
display()                at each frame   ┘ until the scene is left
unload()                 only if launch() was called
release()                always
```

The example of this page is a complete scene whose methods are in that order. It reads its texts, its colors and
the places of its squares from a JSON file, and draws the squares with a texture it computes itself. Each section
below shows one of its steps; the whole scene is at the end of the page.

## Batches

[[example:SceneLifeCycle#batches]]

A batch is a file of `batchs/` in the sources of your game that lists resources by type. The one of the example
declares its JSON file:

[[example:lifecycle/batchs/lifecycle.batch]]

Before [[api:Scene#init(String[])|init]], the engine adds a reference to each resource of the batches and loads the
missing ones on its workers. When you go from one scene to the next, it loads the batches of the new scene before it
removes the references of the old one: a resource both scenes use, such as the font of your interface, stays loaded
and is never read twice.

## init: declare what the batches do not

[[example:SceneLifeCycle#init]]

`init` runs while the batches start to load. Their resources are not ready, and neither are the cameras nor the
virtual scene: `init` only declares. Here it adds a texture made by the code with
[[api:Resources#addPreLoadedResource]], which the engine converts and sends to the GPU with the other resources.

## launch: create what the scene shows

[[example:SceneLifeCycle#launch]]

[[api:Scene#launch(String[])|launch]] runs once every resource of the batches and of `init` is loaded: you can read them, and `camera2D()` and
the virtual scene exist. Create your renderers, texts and objects here. The loading scene stays on screen until the
GL objects you created are sent to the GPU, so the first frame of your scene is complete. Neither `init` nor `launch`
needs `super`.

The file of the batch configures the scene; change it and the scene changes, without touching the code:

[[example:lifecycle/data/sceneLifeCycle.json]]

## update and display: ticks and frames

[[example:SceneLifeCycle#update]]

[[example:SceneLifeCycle#display]]

The engine runs the logic of your game at a fixed rate, the ticks ([[api:EngineConfig#setTps]]), and draws as often
as it can or as you ask, the frames ([[api:EngineConfig#setFps]]). The two are apart so that the game runs at the
same speed on a slow screen and on a fast one:

- `update` holds the logic: inputs, movements, physics. `postUpdate` runs after it, in the same tick, for what must
  see the whole tick done. Call `super` in both: they update the objects added with `addUpdatable`.
- `display` holds the drawing only. It draws on the virtual scene, at the virtual size of your game, then
  `setAndDisplayRealScene()` scales it to the window. `super.display()` draws the objects added with
  `addDisplayable`.

Before each `update`, the engine moves what the scene asked to happen later, its scheduler and its phases
([Later: actions, sequences and phases](../guides/scheduling.md)); it cancels them before `unload`.

A key pressed is seen as pressed by the whole tick, in `update` and in `postUpdate`. A scene change you ask in
`update`, with `sceneManager().setNewScene(...)`, happens at the start of the next tick.

## unload and release: leave the scene

[[example:SceneLifeCycle#unload]]

[[example:SceneLifeCycle#release]]

When the scene is left, the engine calls [[api:Scene#unload()|unload]], then [[api:Scene#release()|release]]. Each
one releases what its partner created:

| Created in | Released in | Called |
|---|---|---|
| `launch` | `unload` | only if `launch` was called; call `super.unload()` |
| `init` | `release` | always, after `unload` when there is one |
| a batch (`getInvolvedBatch`) | the engine | when no batch nor owner references the resource |

`super.unload()` releases the virtual scene and the objects added with `addUpdatable` and `addDisplayable`. The
example adds its texts that way and keeps its squares in a list, which it unloads itself. A renderer you forget to
unload keeps its GL objects and its reference on the texture: the engine counts it as a leak.

[[api:Resources#deleteResource|deleteResource]] removes the texture of `init`. Its GL texture is freed when its last
user lets it go, here the squares, already unloaded.

## A scene left while it loads

The player can leave a scene while its loading scene is still on screen. Then `launch` was never called, so
`unload` is not called either: the engine only calls `release`. That is why what `init` creates goes to `release`
and never to `unload`, and why `release` must not touch the objects of `launch`: they do not exist.

The loading scene comes from [[api:EngineConfig#setLoadingScene]] for the whole game, or from
`createLoadingScene` for one scene. It is a [[api:TemplateSceneLoading]]; it can wait for more than the resources
with `addElementToLoad`, and it can change the scene itself.

## The whole scene

Its `config()` gives the settings of the game: the virtual size, and the plugin that reads the files of the game in
its jar (`assets/lifecycle/`).

[[example:SceneLifeCycle]]

## See also

- [Create a game](../getting-started/create-a-game.md): the first scene of the lesson.
- [Test your game](../getting-started/test-your-game.md): run a scene in a test, which fails on an ERROR or a leak.
