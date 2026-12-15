package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.scenes.combat.CombatInput;
import io.github.mightycode.mightylibdemo.scenes.combat.CombatLevel;
import org.joml.Vector2f;

/**
 * The generic combat of the entities (entities.combat): the player of Java strikes in four directions with a hitbox
 * activated for each strike, an enemy of Lua hurts it on contact (a hitbox that repeats, spaced by the invincibility),
 * is knocked back and blinks while invincible, a lever of Lua struck opens a door (onHit, a topic of the bus), a
 * dummy of Lua strikes with the boxes of its frames. A tour replays at the start; a key of the player takes the hand.
 * The logic is in {@link CombatLevel} (no GL, CombatLevelTest).
 */
public class Combat2D extends Scene {
    private static final float PIXELS_PER_UNIT = 32;

    private CombatLevel level;
    private final CombatInput input = new CombatInput();
    private Text help;
    private Text status;
    private String statusShown = "";

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{CombatLevel.BATCH};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("A tour replays at the start, a key of the player takes the hand",
                        "J L run, I jumps",
                        "T F G H strike up, left, down and right",
                        "Tab draws the boxes")
                .commands("combat",
                        "combat hit <entity> [damage] [dx dy]",
                        "entities list");

        DemoCamera.free(this);
        setClearColor(22, 24, 32, 1f);
        camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
        camera2D().setPos(-1f, -1f);

        level = new CombatLevel(this::decorate);
        level.world().setDebugDrawEnabled(true);

        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 20))
                .setText("Generic combat: hitboxes (red, thick while active) and hurtboxes (yellow, dim while "
                        + "invincible); a tour replays, a key of the player takes the hand\n"
                        + "J L: run   I: jump   T F G H: strike up, left, down, right   Tab: boxes drawn or not\n"
                        + "The enemy hurts on contact and blinks while invincible; strike the lever to open the "
                        + "door; the dummy strikes with the boxes of its frames\n"
                        + "ZQSD / arrows, right drag, wheel: camera   ESC: menu   Commands: combat, combat hit "
                        + "<entity> [damage] [dx dy], entities list");
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(16).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(white)
                .setPosition(new Vector2f(20, 120));
    }

    // A rectangle of the size of the entity, its color by kind; the dummy draws its own animation
    private void decorate(Entity entity, String kind) {
        Color4f color;
        switch (kind) {
            case "player":
                color = new Color4f(0.35f, 0.6f, 1f, 1f);
                break;
            case "enemy":
                color = new Color4f(0.95f, 0.3f, 0.35f, 1f);
                break;
            case "lever":
                color = new Color4f(0.95f, 0.55f, 0.3f, 1f);
                break;
            case "door":
                color = new Color4f(0.6f, 0.6f, 0.65f, 1f);
                break;
            case "solid":
                color = new Color4f(0.3f, 0.32f, 0.4f, 1f);
                break;
            default:
                return;
        }
        RectangleRenderer renderer = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        renderer.setReferenceDirection(EDirection.LeftUp);
        renderer.setColorMode(color);
        renderer.setSizePix(entity.width() * PIXELS_PER_UNIT, entity.height() * PIXELS_PER_UNIT);
        entity.add(new SpriteComponent(renderer));
    }

    @Override
    public void update() {
        super.update();
        IInputManager inputs = context().getInputManager();
        if (inputs.inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        if (inputs.inputPressed(ActionId.TAB))
            level.world().setDebugDrawEnabled(!level.world().isDebugDrawEnabled());

        input.left = inputs.getState(ActionId.ACTOR_LEFT);
        input.right = inputs.getState(ActionId.ACTOR_RIGHT);
        input.jump |= inputs.inputPressed(ActionId.ACTOR_JUMP);
        if (inputs.inputPressed(ActionId.STRIKE_UP))
            input.strike = CombatInput.UP;
        else if (inputs.inputPressed(ActionId.STRIKE_LEFT))
            input.strike = CombatInput.LEFT;
        else if (inputs.inputPressed(ActionId.STRIKE_DOWN))
            input.strike = CombatInput.DOWN;
        else if (inputs.inputPressed(ActionId.STRIKE_RIGHT))
            input.strike = CombatInput.RIGHT;
        if (level.isReplaying() && !input.isEmpty())
            level.takeHand();

        int steps = level.physics().stepsDue();
        for (int i = 0; i < steps; ++i) {
            level.step(input);
            // Pressed once: for the first step only
            input.jump = false;
            input.strike = CombatInput.NONE;
        }
        level.world().debugDraw(debugDraw());

        String text = describe();
        if (!text.equals(statusShown)) {
            statusShown = text;
            status.setText(text);
        }
    }

    private String describe() {
        StringBuilder text = new StringBuilder();
        text.append(level.isReplaying() ? "Tour: " + level.phase() : "Your hand");
        Hurtbox hurtbox = level.player().hurtbox();
        text.append("\nPlayer: ").append(level.player().hitsTaken()).append(" hits taken")
                .append(level.player().lastAttacker().isEmpty() ? "" : " (last: " + level.player().lastAttacker() + ")")
                .append(", ").append(level.player().hitsLanded()).append(" landed")
                .append(level.player().lastTarget().isEmpty() ? "" : " (last: " + level.player().lastTarget() + ")")
                .append(hurtbox.isInvincible() ? ", invincible" : "")
                .append(hurtbox.knockbackRemaining() > 0 ? ", knocked back" : "");
        int[] enemy = level.enemyStats();
        text.append("\nEnemy: ").append(enemy[0]).append(" damage taken, ").append(enemy[1]).append(" contacts given")
                .append("   Lever: ").append(level.isLeverOn() ? "on" : "off")
                .append("   Door: ").append(level.door().isOpen() ? "open" : "closed")
                .append("   Dummy: ").append(level.dummyTaken()).append(" damage taken");
        return text.toString();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        level.world().draw();
        help.display();
        status.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        // The sprites and the animation unload their renderers as their entities leave
        if (level != null)
            level.close();
        if (help != null)
            help.unload();
        if (status != null)
            status.unload();
    }
}
