package io.github.mightycode.mightylib.integrations.links;

import java.io.IOException;

/** Where a {@link LinkService} opens its pages: the browser of the system, the overlay of a store... */
@FunctionalInterface
public interface ILinkOpener {
    /**
     * Opens an address already checked, {@code http} or {@code https}. Main thread.
     *
     * @throws IOException if it can't be opened, with the reason for the log
     */
    void open(String address) throws IOException;
}
