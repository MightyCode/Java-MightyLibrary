package io.github.mightycode.mightylib.integrations.links;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

/**
 * The link service of the engine: only whole web addresses reach its opener, never a file nor a program, whoever gave
 * the address (a file of the game, a mod). While a replay is played nothing is opened, and the call succeeds.
 */
public final class LinkService implements ILinkService {
    private final Engine engine;
    private final ILinkOpener opener;

    /**
     * To open the pages elsewhere than in the browser of the system:
     * {@code registry.services().replace(EngineServices.LINKS, engine -> new LinkService(engine, opener))}.
     */
    public LinkService(Engine engine, ILinkOpener opener) {
        this.engine = Objects.requireNonNull(engine, "engine");
        this.opener = Objects.requireNonNull(opener, "opener");
    }

    @Override
    public boolean open(String address) {
        if (!engine.mainThread().isCurrent())
            throw new IllegalStateException("A link is opened on the main thread");

        if (!isWebAddress(address)) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Link refused, not a whole http or https address: "
                    + withoutQuery(address));
            return false;
        }
        if (engine.replays().isPlaying()) {
            Logger.Info(Logger.CATEGORY_ENGINE, "Link not opened during a replay: " + withoutQuery(address));
            return true;
        }

        try {
            opener.open(address);
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_ENGINE, "Link not opened: " + withoutQuery(address) + " (" + e.getMessage()
                    + ")");
            return false;
        }
        Logger.Info(Logger.CATEGORY_ENGINE, "Link opened: " + withoutQuery(address));
        return true;
    }

    // The system opens anything it is given, a program included: the scheme is what protects the player
    private static boolean isWebAddress(String address) {
        if (address == null)
            return false;
        try {
            URI uri = new URI(address);
            // The authority rather than the host: null for a name with an underscore
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getRawAuthority() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    // The log may be sent with a report: what follows the page can name the player. One line, whatever the address
    private static String withoutQuery(String address) {
        return address == null ? "null" : address.split("[?#]", 2)[0].replaceAll("\\p{Cntrl}", " ");
    }
}
