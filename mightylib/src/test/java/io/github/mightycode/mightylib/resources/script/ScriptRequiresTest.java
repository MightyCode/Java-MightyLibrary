package io.github.mightycode.mightylib.resources.script;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The require of a script file found without running it, and the names refused
class ScriptRequiresTest {
    private static List<String> names(String source) {
        return ScriptRequires.Parse(source.getBytes(StandardCharsets.UTF_8)).stream().map(require -> require.name)
                .collect(Collectors.toList());
    }

    private static List<String> found(String source) {
        return ScriptRequires.Parse(source.getBytes(StandardCharsets.UTF_8)).stream().map(Object::toString)
                .collect(Collectors.toList());
    }

    @Test
    void everyWayToWriteAPlainName() {
        assertEquals(List.of("a", "b/c", "d", "e", "f", "g"), names("local a = require(\"a\")\n"
                + "local b = require('b/c')\n"
                + "local d = require \"d\"\n"
                + "local e = require'e'\n"
                + "local f = require [[f]]\n"
                + "local g = require( \n \"g\" \n )\n"));
    }

    @Test
    void theLineOfEachRequire() {
        assertEquals(List.of("a:1", "b:4", "a:6"), found("local a = require(\"a\")\n"
                + "--[[ a comment\n"
                + "on two lines ]]\n"
                + "local b = require(\"b\")\n"
                + "local text = [[\nlong]] local again = require(\"a\")\n"));
    }

    @Test
    void commentsAndStringsAreSkipped() {
        assertEquals(List.of("kept", "last"), names("-- require(\"short\")\n"
                + "--[[ require(\"long\") ]]\n"
                + "--[==[ require(\"level\") ]] still inside ]==]\n"
                + "local a = \"require('double')\"\n"
                + "local b = 'require(\"single\")'\n"
                + "local c = [[ require(\"bracket\") ]]\n"
                + "local d = [=[ ]] require(\"levelled\") ]=]\n"
                + "local e = \"an escaped \\\" quote require('escaped')\"\n"
                + "local kept = require(\"kept\") -- require(\"after\")\n"
                + "local last = require(\"last\")"));
    }

    @Test
    void aComputedNameIsIgnored() {
        assertEquals(List.of("plain"), names("local folder = \"common/\"\n"
                + "local a = require(folder .. \"effect\")\n"
                + "local b = require(\"common/\" .. name)\n"
                + "local c = require(name)\n"
                + "local d = require(\"plain\")\n"
                + "local e = require\n"
                + "local f = require(\"with\\\\escape\")\n"));
    }

    @Test
    void onlyTheGlobalRequire() {
        assertEquals(List.of("global", "joined"), names("local a = loader.require(\"field\")\n"
                + "local b = loader:require(\"method\")\n"
                + "local c = required(\"longer\")\n"
                + "local d = my_require(\"prefixed\")\n"
                + "local e = require(\"global\")\n"
                + "local f = \"text\" .. require(\"joined\")\n"));
    }

    @Test
    void anUnfinishedTextEndsTheReading() {
        assertEquals(List.of("a"), names("local a = require(\"a\")\nlocal b = [[ never closed require(\"b\")"));
        assertEquals(List.of(), names("--[[ never closed require(\"b\")"));
        assertEquals(List.of(), names("require(\"unfinished"));
        assertEquals(List.of(), names(""));
    }

    @Test
    void aNameThatNamesAScript() {
        assertNull(ScriptRequires.Refusal("lever"));
        assertNull(ScriptRequires.Refusal("mechanisms/lever"));
        assertNull(ScriptRequires.Refusal("a/b/c_d-2"));
    }

    @Test
    void aRefusedNameSaysHowToWriteIt() {
        assertTrue(ScriptRequires.Refusal("common.effect").endsWith("write require(\"common/effect\")"));
        assertTrue(ScriptRequires.Refusal("common/effect.lua").endsWith("write require(\"common/effect\")"));
        assertTrue(ScriptRequires.Refusal("/common/effect").endsWith("write require(\"common/effect\")"));
        assertTrue(ScriptRequires.Refusal("scripts/common/effect.lua").endsWith("write require(\"common/effect\")"));
        assertTrue(ScriptRequires.Refusal("common\\effect").endsWith("write require(\"common/effect\")"));
        assertTrue(ScriptRequires.Refusal("common//effect/").endsWith("write require(\"common/effect\")"));
        assertTrue(ScriptRequires.Refusal("../secret").endsWith("'..' is refused"));
        assertTrue(ScriptRequires.Refusal("a/../b").endsWith("'..' is refused"));
        assertNotNull(ScriptRequires.Refusal(""));
        assertNotNull(ScriptRequires.Refusal("."));
    }

    private static int componentsLine(String source) {
        return ScriptRequires.Read(source.getBytes(StandardCharsets.UTF_8)).componentsLine;
    }

    @Test
    void theLineOfTheComponents() {
        assertEquals(3, componentsLine("local T = {}\n-- T.components = {}\nT.components = {\n body = {} }\n"));
        assertEquals(2, componentsLine("return {\n  components = function(props) end,\n}"));
        assertEquals(0, componentsLine("if t.components == nil then end\nlocal s = 'components = 1'"), "neither "
                + "compared nor in a string");
        assertEquals(1, componentsLine("T.components\t= {} T.components = {}"), "the first one");
        assertEquals(0, componentsLine("local x = 1"));
        assertEquals(2, componentsLine("local T = {}\nfunction T.components(props) end"));
    }

    private static List<String> spawns(String source) {
        return ScriptRequires.Read(source.getBytes(StandardCharsets.UTF_8)).spawns.stream().map(Object::toString)
                .collect(Collectors.toList());
    }

    private static List<String> sets(String source) {
        return ScriptRequires.Read(source.getBytes(StandardCharsets.UTF_8)).sets.stream().map(Object::toString)
                .collect(Collectors.toList());
    }

    @Test
    void theScriptsNamedBySpawn() {
        String source = "local shot = self:spawn(\"weapons/shot\", 4, 2, { speed = 3 })\n"
                + "entities.spawn('mobs/bat', x, y)\n"
                + "spawn( [[plain]] )\n"
                + "-- self:spawn(\"in/comment\", 0, 0)\n"
                + "local text = \"self:spawn('in/text', 0, 0)\"\n"
                + "self:spawn(name, 0, 0)\n"
                + "self:spawn(\"computed/\" .. kind, 0, 0)\n"
                + "function Gun:spawn(script, x, y) end\n"
                + "self:spawn \"no/parenthesis\"\n"
                + "respawn(\"other/function\", 0, 0)\n";
        assertEquals(List.of("weapons/shot:1", "mobs/bat:2", "plain:3"), spawns(source));
        assertEquals(List.of(), sets(source));
        assertEquals(List.of(), names(source), "no require");
    }

    private static List<String> sounds(String source) {
        return ScriptRequires.Read(source.getBytes(StandardCharsets.UTF_8)).sounds.stream().map(Object::toString)
                .collect(Collectors.toList());
    }

    @Test
    void theSoundsNamedByTheCalls() {
        String source = "sound.play(\"click\")\n"
                + "sound.playAt('drip', x, y, 0.5)\n"
                + "self:playSound( [[levers/pull]], 1)\n"
                + "local text = \"a\" .. sound.play(\"joined\")\n"
                + "-- sound.play(\"in/comment\")\n"
                + "local text = \"sound.play('in/text')\"\n"
                + "sound.play(name)\n"
                + "sound.play(\"computed/\" .. kind)\n"
                + "self.animation:play(\"clip\")\n"
                + "self.light:play(\"flame\")\n"
                + "self.sound.play(\"field\")\n"
                + "music.play(\"other/module\")\n"
                + "play(\"alone\")\n"
                + "sound.stop(\"other/function\")\n"
                + "function Gun:playSound(name) end\n"
                + "local sound = 3 play.play(\"no\")\n";
        assertEquals(List.of("click:1", "drip:2", "levers/pull:3", "joined:4"), sounds(source));
        assertEquals(List.of(), sets(source));
        assertEquals(List.of(), spawns(source));
    }

    @Test
    void theMusicsNamedByTheCalls() {
        String source = "music.play(\"cave\")\n"
                + "music.play('town', 2, 'calm')\n"
                + "music.mix(\"fight\")\n"
                + "music.play(name)\n"
                + "self.music.play(\"field\")\n"
                + "sound.play(\"click\")\n"
                + "-- music.play(\"in/comment\")\n"
                + "play(\"alone\")\n";
        assertEquals(List.of("cave:1", "town:2"), ScriptRequires.Read(source.getBytes(StandardCharsets.UTF_8)).musics
                .stream().map(Object::toString).collect(Collectors.toList()));
        assertEquals(List.of("click:6"), sounds(source));
    }

    @Test
    void theSoundNamedByTheComponents() {
        assertEquals(List.of("hum:4", "chime:11"), sounds("local Machine = {}\n"
                + "Machine.components = {\n"
                + "    hurtbox = { name = \"body\" },\n"
                + "    sound = { loop = true, name = \"hum\", other = { name = \"deeper\" } },\n"
                + "    marker = { name = \"after\" },\n"
                + "}\n"
                + "local other = { sound = { name = \"outside/components\" } }\n"
                + "function Machine:init()\n"
                + "    self.name = \"machine\"\n"
                + "    self.sound:play()\n"
                + "    self:playSound(\"chime\")\n"
                + "end\n"));
        // Components made by a function, a computed name, a sound taken from elsewhere
        assertEquals(List.of("wind:3"), sounds("Door.components = function(props)\n"
                + "    return { body = {}, sound = {\n"
                + "        name = 'wind' } }\n"
                + "end\n"));
        assertEquals(List.of(), sounds("Door.components = { sound = { name = \"door_\" .. kind } }\n"));
        assertEquals(List.of(), sounds("Door.components = { sound = base, marker = { name = \"flag\" } }\n"));
    }

    @Test
    void theSetsNamedByEffectAndByTheComponents() {
        assertEquals(List.of("lever:3", "sparks:8", "smoke:9"), sets("local Lever = {}\n"
                + "Lever.components = {\n"
                + "    animation = { set = \"lever\", clip = \"off\" },\n"
                + "    body = { role = \"kinematic\" },\n"
                + "}\n"
                + "local other = { set = \"outside/components\" }\n"
                + "function Lever:onAnimationEvent(name)\n"
                + "    self:effect(\"sparks\", \"burst\", 0, 0)\n"
                + "    entities.effect('smoke', 'puff', self:x(), self:y())\n"
                + "    self:effect(set, \"burst\", 0, 0)\n"
                + "end\n"));
        // Components made by a function, a computed set
        assertEquals(List.of("door:2"), sets("Door.components = function(props)\n"
                + "    return { animation = { set = \"door\" } }\n"
                + "end\n"
                + "local later = { set = \"after/the/components\" }\n"));
        // Every table of the function, to its end, whatever its blocks
        String tables = "    local lamp = { set = \"lamp\" }\n"
                + "    if props.Open then return { animation = { set = \"open\" } } end\n"
                + "    for i = 1, 3 do repeat local f = function() end until true end\n"
                + "    while false do end\n"
                + "    return { animation = { set = \"closed\" }, light = lamp }\n"
                + "end\n"
                + "local later = { set = \"after/the/components\" }\n";
        for (String head : new String[]{"Door.components = function(props)\n", "function Door.components(props)\n",
                "function Door:components()\n"})
            assertEquals(List.of("lamp:2", "open:3", "closed:6"), sets(head + tables), head);
        // Not the declaration: a function of the file, a call
        assertEquals(List.of(), sets("local function components() return { set = \"other\" } end\n"));
        assertEquals(List.of(), sets("print(function() end, Door.components, { set = \"other\" })\n"));
        assertEquals(List.of(), sets("Door.components = { animation = { set = \"door_\" .. kind } }\n"));
        assertEquals(List.of("dungeon:1", "smoke:1"), sets("Pillar.components = { tiles = { set = \"dungeon\", "
                + "tiles = {31, 33} }, animation = { set = \"smoke\" } }\n"));
        // Components taken from another table: the next table is not the declaration
        assertEquals(List.of(), sets("Door.components = Base.components\n"
                + "local later = { set = \"after/the/components\" }\n"));
        assertEquals(List.of(), sets("Door.components = functionsOfDoors.components\n"
                + "local later = { set = \"after/the/components\" }\n"));
    }

    private static List<String> particles(String source) {
        return ScriptRequires.Read(source.getBytes(StandardCharsets.UTF_8)).particles.stream().map(Object::toString)
                .collect(Collectors.toList());
    }

    @Test
    void theParticleEffectsNamedByBurstAndByTheComponents() {
        String torch = "local Torch = {}\n"
                + "Torch.components = {\n"
                + "    animation = { set = \"torch\" },\n"
                + "    particles = { effect = \"smoke\", rate = 2 },\n"
                + "}\n"
                + "local other = { effect = \"outside/components\" }\n"
                + "function Torch:onHit()\n"
                + "    self:burst(\"sparks\", 0, 0)\n"
                + "    entities.burst('dust', self:x(), self:y())\n"
                + "    self:burst(name, 0, 0)\n"
                + "    self:effect(\"flash\", \"burst\", 0, 0)\n"
                + "    -- self:burst(\"in/comment\", 0, 0)\n"
                + "end\n";
        assertEquals(List.of("smoke:4", "sparks:8", "dust:9"), particles(torch));
        assertEquals(List.of("torch:3", "flash:11"), sets(torch), "an effect of a clip is no effect of particles");
        assertEquals(List.of(), particles("Torch.components = { particles = { effect = \"smoke_\" .. kind } }\n"));
    }
}
