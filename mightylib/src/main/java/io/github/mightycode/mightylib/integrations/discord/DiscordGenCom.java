package io.github.mightycode.mightylib.integrations.discord;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandSyntaxException;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.word;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

// The presence on Discord: its state (the account of the player in the data only), an activity to try, clear,
// enable, disable
final class DiscordGenCom extends BaseCommand {
    static final String COMMAND_NAME = "discord";

    // A text of the activity: 2 to 128 characters (quoted when it has spaces)
    private static final ArgumentType<String> ACTIVITY_TEXT = new ArgumentType<String>() {
        @Override
        public String parse(String word, CommandContext context) {
            int length = word.codePointCount(0, word.length());
            if (length < DiscordActivity.MIN_TEXT_LENGTH || length > DiscordActivity.MAX_TEXT_LENGTH)
                throw CommandSyntaxException.expected("a text of " + DiscordActivity.MIN_TEXT_LENGTH + " to "
                        + DiscordActivity.MAX_TEXT_LENGTH + " characters", word);
            return word;
        }

        @Override
        public String describe() {
            return "text " + DiscordActivity.MIN_TEXT_LENGTH + ".." + DiscordActivity.MAX_TEXT_LENGTH;
        }
    };

    private final Supplier<IDiscordService> service;

    DiscordGenCom() {
        this(() -> Views.engine().service(DiscordServices.PRESENCE));
    }

    // The service read when the command runs (tests give their own)
    DiscordGenCom(Supplier<IDiscordService> service) {
        super(Identifier.of(DiscordPlugin.NAMESPACE, COMMAND_NAME), ECommandLevel.DEV,
                "Presence on Discord: state, activity wanted and sent, and an activity to try");
        this.service = Objects.requireNonNull(service, "service");
    }

    @Override
    protected void syntax(CommandNode root) {
        root.executes("State, application, path, activity wanted and shown, counters (account in the data)",
                        context -> show())
                .then(literal("set", "Sets an activity to try (the texts with spaces quoted)")
                        .option(Option.of("details", "First line").value("details", ACTIVITY_TEXT))
                        .option(Option.of("state", "Second line").value("state", ACTIVITY_TEXT))
                        .option(Option.of("large", "Key of an image of the application, or an URL")
                                .value("large", word()))
                        .executes("Shows this activity, the elapsed time from now", this::set))
                .then(literal("clear", "Clears the activity").executes("Clears the activity", context -> clear()))
                .then(literal("enable", "Connects to Discord again (option of the player)")
                        .executes("Connects to Discord again", context -> enable(true)))
                .then(literal("disable", "Clears the activity and disconnects (option of the player)")
                        .executes("Clears the activity and disconnects", context -> enable(false)));
    }

    private CommandResult show() {
        IDiscordService presence = service.get();
        JSONObject data = describe(presence);
        String message = "Discord " + data.getString("state");
        if (data.has("reason"))
            message += " (" + data.getString("reason") + ")";
        if (!presence.isEnabled())
            message += ", disabled by the game";
        if (data.has("path") && !data.isNull("path"))
            message += ", connected to " + data.getString("path");
        DiscordActivity activity = presence.activity();
        message += activity == null ? ", no activity" : ", activity " + activity;
        return CommandResult.ok(message, data);
    }

    private CommandResult set(CommandContext context) {
        DiscordActivity.Builder builder = DiscordActivity.builder().startNow();
        if (context.has("details"))
            builder.details(context.get("details"));
        if (context.has("state"))
            builder.state(context.get("state"));
        if (context.has("large"))
            builder.largeImage(context.get("large"), null);
        DiscordActivity activity;
        try {
            activity = builder.build();
        } catch (IllegalArgumentException e) {
            return CommandResult.error(e.getMessage());
        }
        IDiscordService presence = service.get();
        presence.setActivity(activity);
        return CommandResult.ok("Activity set: " + activity, describe(presence));
    }

    private CommandResult clear() {
        IDiscordService presence = service.get();
        presence.clearActivity();
        return CommandResult.ok("Activity cleared", describe(presence));
    }

    private CommandResult enable(boolean enabled) {
        IDiscordService presence = service.get();
        presence.setEnabled(enabled);
        return CommandResult.ok(enabled ? "Discord presence enabled" : "Discord presence disabled",
                describe(presence));
    }

    private static JSONObject describe(IDiscordService presence) {
        if (presence instanceof DiscordPresenceService)
            return ((DiscordPresenceService) presence).describe();
        // A service of the game that replaced this one
        JSONObject data = new JSONObject();
        data.put("state", presence.state().name().toLowerCase(Locale.ROOT));
        data.put("enabled", presence.isEnabled());
        data.put("implementation", presence.getClass().getName());
        DiscordActivity activity = presence.activity();
        data.put("wanted", activity == null ? JSONObject.NULL : activity.toJson());
        return data;
    }
}
