package dev.myah.account;

import static org.junit.Assert.assertEquals;

import dev.myah.config.AccountRecord;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class AccountLibraryTest {
    private static AccountRecord account(String name, String type, long lastLogin, String... tags) {
        AccountRecord account = new AccountRecord(name, "", type, "secret");
        account.lastLogin = lastLogin;
        account.tags = new ArrayList<String>(Arrays.asList(tags));
        return account;
    }

    private static List<String> names(List<AccountRecord> accounts) {
        List<String> names = new ArrayList<String>();
        for (AccountRecord account : accounts) names.add(account.username);
        return names;
    }

    private final List<AccountRecord> accounts = Arrays.asList(
        account("Zed", "Cracked", 50L),
        account("Amy", "MS Login", 10L, "main"),
        account("Bob", "Cookie File", 30L, "bedwars", "main"),
        account("Cat", "Refresh Token", 40L),
        account("Dan", "Session Token", 20L, "alt"));

    @Test
    public void groupsStoredTypesIntoLoginMethods() {
        assertEquals(AccountLibrary.METHOD_REFRESH, AccountLibrary.method("Refresh Token"));
        assertEquals(AccountLibrary.METHOD_COOKIE, AccountLibrary.method("Cookie File"));
        assertEquals(AccountLibrary.METHOD_COOKIE, AccountLibrary.method("Session Token"));
        assertEquals(AccountLibrary.METHOD_MICROSOFT, AccountLibrary.method("MS Login"));
        assertEquals(AccountLibrary.METHOD_OFFLINE, AccountLibrary.method("Cracked"));
        assertEquals(AccountLibrary.METHOD_OTHER, AccountLibrary.method(""));
    }

    @Test
    public void sortsByMethodTagNameAndRecent() {
        assertEquals(Arrays.asList("Cat", "Bob", "Dan", "Amy", "Zed"),
            names(AccountLibrary.arrange(accounts, AccountLibrary.SORT_METHOD, AccountLibrary.FILTER_ALL, "", account -> false)));
        assertEquals(Arrays.asList("Dan", "Bob", "Amy", "Cat", "Zed"),
            names(AccountLibrary.arrange(accounts, AccountLibrary.SORT_TAG, AccountLibrary.FILTER_ALL, "", account -> false)));
        assertEquals(Arrays.asList("Amy", "Bob", "Cat", "Dan", "Zed"),
            names(AccountLibrary.arrange(accounts, AccountLibrary.SORT_NAME, AccountLibrary.FILTER_ALL, "", account -> false)));
        // Recent: the logged-in account first, then most recent login.
        assertEquals(Arrays.asList("Amy", "Zed", "Cat", "Bob", "Dan"), names(AccountLibrary.arrange(accounts,
            AccountLibrary.SORT_RECENT, AccountLibrary.FILTER_ALL, "", account -> "Amy".equals(account.username))));
    }

    @Test
    public void filtersByMethodOrTagAndSearchesTags() {
        assertEquals(Arrays.asList("Bob", "Dan"),
            names(AccountLibrary.arrange(accounts, AccountLibrary.SORT_NAME, AccountLibrary.METHOD_COOKIE, "", account -> false)));
        assertEquals(Arrays.asList("Amy", "Bob"),
            names(AccountLibrary.arrange(accounts, AccountLibrary.SORT_NAME, AccountLibrary.TAG_FILTER + "MAIN", "", account -> false)));
        assertEquals(Arrays.asList("Bob"),
            names(AccountLibrary.arrange(accounts, AccountLibrary.SORT_NAME, AccountLibrary.FILTER_ALL, "bedw", account -> false)));
        assertEquals(Arrays.asList("All", "Refresh Token", "Cookie", "Microsoft", "Offline", "#alt", "#bedwars", "#main"),
            AccountLibrary.filters(accounts));
    }

    @Test
    public void cleansTags() {
        assertEquals(Arrays.asList("main", "Bed Wars", "abcdefghijklmnop"),
            AccountLibrary.parseTags(" main , MAIN, §cBed   Wars,, abcdefghijklmnopqrstu"));
        assertEquals(AccountLibrary.MAX_TAGS, AccountLibrary.parseTags("a,b,c,d,e,f,g,h").size());
        assertEquals("main, alt", AccountLibrary.joinTags(Arrays.asList("main", "alt")));
    }

    @Test
    public void describesBanStatusAndLastLogin() {
        assertEquals("Not banned", AccountLibrary.banStatus("Unb"));
        assertEquals("Banned (30 days)", AccountLibrary.banStatus("30d"));
        assertEquals("Permanently banned", AccountLibrary.banStatus("perm"));
        assertEquals("Check failed", AccountLibrary.banStatus("err"));
        assertEquals("Not checked", AccountLibrary.banStatus("--"));
        assertEquals("Never", AccountLibrary.ago(0L, 1000L));
        assertEquals("5 min ago", AccountLibrary.ago(0L + 1L, 1L + 5L * 60000L));
        assertEquals("2 days ago", AccountLibrary.ago(1L, 1L + 2L * 86400000L));
    }
}
