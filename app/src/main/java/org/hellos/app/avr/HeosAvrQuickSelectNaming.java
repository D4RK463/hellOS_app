// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import org.w3c.dom.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Renames the quick selects of the original Denon HEOS AVR over its UPnP service (actions
 * {@code GetQuickSelectNames} and {@code SetQuickSelectNames} of {@link ActClient}).
 *
 * <p>Found out on a HEOS AVR: the names are {@code <QuickSelectNames><QS1>…</QS1>…<QS6>…</QS6>}.
 * A document with a single {@code QSn} renames only that one. Names are stored up to 64
 * characters (longer ones are cut by the device), umlauts work. The HEOS protocol reports the new
 * name after about 3 seconds.
 */
public final class HeosAvrQuickSelectNaming implements QuickSelectNaming {

    private static final String ROOT = "QuickSelectNames";

    private final ActClient act;

    /** @param host IP address or host name of the AVR */
    public HeosAvrQuickSelectNaming(String host) {
        this.act = new ActClient(host);
    }

    @Override
    public String host() {
        return act.host();
    }

    @Override
    public List<String> names() throws IOException {
        return names(act.document("Get" + ROOT, ROOT));
    }

    @Override
    public String rename(int id, String name) throws IOException {
        String update = update(id, name);
        act.send("Set" + ROOT, ROOT, update);
        String stored = name(act.document("Get" + ROOT, ROOT), id);
        if (stored == null || !stored.equals(clean(name))) {
            throw new AvrException("The device did not store the name");
        }
        return stored;
    }

    /** The document that renames one quick select. */
    static String update(int id, String name) {
        if (id < 1 || id > 99) {
            throw new IllegalArgumentException("Invalid quick select id " + id);
        }
        String cleaned = clean(name);
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("The name is empty");
        }
        String element = "QS" + id;
        return "<" + ROOT + "><" + element + ">" + ActClient.escape(cleaned) + "</" + element + "></" + ROOT + ">";
    }

    /** The names {@code QS1}, {@code QS2}, … of a {@code QuickSelectNames} document, up to the first gap. */
    static List<String> names(String document) throws AvrException {
        Element root = Xml.root(document, ROOT);
        List<String> names = new ArrayList<>();
        for (Element element = Xml.child(root, "QS1"); element != null;
             element = Xml.child(root, "QS" + (names.size() + 1))) {
            names.add(element.getTextContent());
        }
        return names;
    }

    /** The name of a quick select in a {@code QuickSelectNames} document; {@code null} if missing. */
    static String name(String document, int id) throws AvrException {
        List<String> names = names(document);
        return id >= 1 && id <= names.size() ? names.get(id - 1) : null;
    }

    /** Trimmed, without control characters, at most {@link #MAX_NAME_LENGTH} characters. */
    static String clean(String name) {
        String cleaned = name.replaceAll("\\p{Cntrl}", " ").strip();
        if (cleaned.codePointCount(0, cleaned.length()) > MAX_NAME_LENGTH) {
            cleaned = cleaned.substring(0, cleaned.offsetByCodePoints(0, MAX_NAME_LENGTH)).strip();
        }
        return cleaned;
    }
}
