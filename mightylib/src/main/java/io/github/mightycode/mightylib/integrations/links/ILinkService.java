package io.github.mightycode.mightylib.integrations.links;

import io.github.mightycode.mightylib.services.IEngineService;

/**
 * Opens web pages for the player (service mightylib:links, Engine.links): the page of the game, its sources, a report
 * form. {@link LinkService} by default, in the browser of the system.
 */
public interface ILinkService extends IEngineService {
    /**
     * Opens a web page out of the game, which usually loses the focus. The call lasts as long as the system takes to
     * start the browser. Main thread, once per press: each call opens the page again.
     *
     * @param address the whole address, {@code http://} or {@code https://}
     * @return false when nothing was opened (address refused, no browser), the reason in the log: show the address to
     * the player instead. True means the system took the address, not that the page was loaded
     */
    boolean open(String address);
}
