package io.github.mightycode.mightylib.scripting.internal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import party.iroiro.luajava.Lua;
import party.iroiro.luajava.lua54.Lua54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// The reals of the scripts keep their point when the system writes its numbers with a comma
@Isolated("changes the LC_NUMERIC of the process, read by every state of Lua")
class ScriptNumberLocaleTest {
    // Locales whose numbers have a comma, one of them is installed on most systems in such a language (the last two
    // are the names of Windows)
    private static final String[] COMMA_LOCALES = {"fr_FR.UTF-8", "fr_FR.utf8", "de_DE.UTF-8", "de_DE.utf8",
            "es_ES.UTF-8", "it_IT.UTF-8", "ru_RU.UTF-8", "pt_BR.UTF-8", "nl_NL.UTF-8", "fr-FR", "French_France.1252"};

    @AfterEach
    void back() {
        LuaScriptService.NumericLocale("C");
    }

    // A real written by a bare state of Lua, in the locale of the process
    private static String bareText(double value) {
        try (Lua bare = new Lua54()) {
            bare.getGlobal("tostring");
            bare.push(value);
            bare.pCall(1, 1);
            return bare.toString(-1);
        }
    }

    // Puts a locale with a comma, as the JVM does at its start on a system in French; false when none is installed
    private static boolean commaLocale() {
        for (String locale : COMMA_LOCALES) {
            if (LuaScriptService.NumericLocale(locale) != null && "0,5".equals(bareText(0.5)))
                return true;
        }
        return false;
    }

    @Test
    void aStateOpenedUnderALocaleWithACommaWritesItsRealsWithAPoint() {
        assumeTrue(commaLocale(), "no locale with a comma is installed");

        LuaScriptService service = ScriptTesting.Open();
        try {
            assertEquals("3.0", service.eval("1.5 * 2"));
            assertEquals("\"0.25 2.5 1.5\"", service.eval("tostring(0.25) .. string.format(' %g %.1f', 2.5, 1.5)"));
            // Read back: the text given to Java parses in any locale of Java
            assertEquals(3.1415926535898, Double.parseDouble(service.eval("math.pi")));
            assertEquals("1.5, 2.0", service.eval("tonumber('1.5'), tonumber('0.5') * 4"));
        } finally {
            service.terminate();
        }
        assertEquals("0.5", bareText(0.5), "the locale of the whole process");
    }
}
