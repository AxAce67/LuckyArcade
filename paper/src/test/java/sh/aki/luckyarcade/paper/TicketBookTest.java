package sh.aki.luckyarcade.paper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class TicketBookTest {
    @TempDir Path dir;

    @Test
    void brokenOrPartialLedgerNeverOpensForWriting() throws Exception {
        Path file = dir.resolve("players.yml");
        for (String bad : new String[]{"players: [", "other: 0", "players: false",
                "players:\n  " + UUID.randomUUID() + ": {tickets: 12, earned: 15}\n  bad: 9",
                "players:\n  " + UUID.randomUUID() + ": {tickets: abc, earned: 1}"}) {
            Files.writeString(file, bad);
            assertThrows(IllegalStateException.class, () -> new TicketBook(file.toFile(), Logger.getAnonymousLogger()));
            assertEquals(bad, Files.readString(file));
        }
    }

    @Test
    void failureToReplaceLedgerDoesNotDebit() throws Exception {
        Path file = dir.resolve("players.yml");
        UUID id = UUID.randomUUID();
        String text = "players:\n  " + id + ": {tickets: 12, earned: 15}";
        Files.writeString(file, text);
        var book = new TicketBook(file.toFile(), Logger.getAnonymousLogger());
        Files.createDirectory(dir.resolve("players.yml.tmp"));
        assertFalse(book.reserve(id, 10, null));
        assertEquals(text, Files.readString(file));
        Files.delete(dir.resolve("players.yml.tmp"));
        assertTrue(book.save());
        assertEquals(12, DataFile.read(file.toFile(), "players").getLong("players." + id + ".tickets"));
    }

    @Test
    void replayOnlyItemsMissingFromTheSavedInventory() {
        assertEquals(0, TicketBook.received(12, 3, 9));
        assertEquals(2, TicketBook.received(12, 3, 11));
        assertEquals(3, TicketBook.received(12, 3, 12));
        assertEquals(0, TicketBook.received(13, 1, 12));
    }

    @Test
    void invalidMachinesDoNotReplaceTheOriginalList() throws Exception {
        Path file = dir.resolve("machines.yml");
        for (String entry : new String[]{"not a map", "{kind: unknown, id: " + UUID.randomUUID()
                + ", world: world, x: 0, y: 0, z: 0, facing: 1}"}) {
            String original = "machines:\n  - " + entry + "\n";
            Files.writeString(file, original);
            assertThrows(IllegalStateException.class, () -> Machines.readMachines(file.toFile()));
            assertEquals(original, Files.readString(file));
        }
    }

    @Test
    void overflowLeavesBothCountersAlone() {
        var a = new TicketBook.Account();
        a.tickets = 3;
        a.earned = Long.MAX_VALUE;
        assertThrows(ArithmeticException.class, () -> TicketBook.credit(a, 1));
        assertEquals(3, a.tickets);
        assertEquals(Long.MAX_VALUE, a.earned);
    }

    @Test
    void invalidPrizeReloadKeepsLastGoodListAndBlocksWrites() throws Exception {
        Path f = dir.resolve("prizes.yml");
        Files.writeString(f, "counter: []\ncrane:\n  - tickets: 5\n");
        Prizes prizes = new Prizes(f.toFile(), Logger.getAnonymousLogger());
        prizes.load();
        String bad = "counter: []\ncrane:\n  - tickets: 7\n  - bad\n";
        Files.writeString(f, bad);
        assertThrows(java.io.UncheckedIOException.class, prizes::load);
        assertEquals(5, prizes.crane().getFirst().tickets());
        assertThrows(java.io.UncheckedIOException.class, () -> prizes.remove(0));
        assertEquals(bad, Files.readString(f));
        assertThrows(IllegalArgumentException.class, () -> Prizes.positiveCost(0));
        assertEquals(1, Prizes.positiveCost(1));
    }

    @Test
    void failedPrizeWriteRetainsBothCopies() throws Exception {
        Path f = dir.resolve("prizes.yml");
        String original = "counter: []\ncrane:\n  - tickets: 5\n";
        Files.writeString(f, original);
        Prizes prizes = new Prizes(f.toFile(), Logger.getAnonymousLogger());
        prizes.load();
        Path obstruction = Files.createDirectory(dir.resolve("prizes.yml.tmp"));
        assertThrows(java.io.UncheckedIOException.class, () -> prizes.remove(0));
        assertEquals(original, Files.readString(f));
        assertEquals(1, prizes.crane().size());
        Files.delete(obstruction);
        assertTrue(prizes.remove(0));
        assertEquals(original, Files.readString(dir.resolve("prizes.yml.bak")));
        prizes.load();
        assertTrue(prizes.crane().isEmpty());
    }
}
