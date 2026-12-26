package org.orion.radar;
import java.util.ArrayList;
import java.util.List;

final class LocalAssetIndexCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected rejection");
    }
    public static void main(String[] args) {
        var a = new LocalAssetIndex.Entry("Énergie fictive", "EF", "XPAR", "FR0000000001", "123");
        var b = new LocalAssetIndex.Entry("Énergie fictive", "EF", "XBRU", "FR0000000001", "123");
        var c = new LocalAssetIndex.Entry("Autre énergie", "AE", "XPAR", "", "");
        var index = new LocalAssetIndex(List.of(a, b, c, a));
        check(index.size() == 3);
        check(index.search("ef").total() == 2);
        check(index.search("FR0000000001").total() == 2);
        check(index.search("ENERGIE").entries().get(0).equals(b));
        check(index.search("energie fictive").total() == 2);
        check(index.search("ef @xpar").entries().equals(List.of(a)));
        check(index.search("FR0000000001 @XBRU").entries().equals(List.of(b)));
        check(index.search("energie @xpar").total() == 2);
        check(index.search("ef @unknown").total() == 0);
        check(index.search("ef @").total() == 0);
        check(index.search("ef @xp").total() == 0);
        check(index.search("fictive energie").total() == 2);
        check(index.search("fictive   energie @XPAR").entries().equals(List.of(a)));
        check(index.search("fictive autre").total() == 0);
        check(index.search("不存在").total() == 0);
        check(index.search("   ").total() == 0);
        rejects(() -> index.search("a".repeat(101)));
        rejects(() -> new LocalAssetIndex.Entry("test\n", "X", "Y", "", ""));
        rejects(() -> new LocalAssetIndex.Entry("test", "X", "Y", "INVALID", ""));
        rejects(() -> new LocalAssetIndex(List.of()));
        List<LocalAssetIndex.Entry> many = new ArrayList<>();
        for (int i=0;i<50;i++) many.add(new LocalAssetIndex.Entry("Test " + i, "T"+i, "X", "", ""));
        var paged = new LocalAssetIndex(many);
        var result = paged.search("test");
        check(result.entries().size() == 30 && result.total() == 50);
        var second = paged.search("test", 1);
        check(result.page() == 0 && result.pages() == 2);
        check(second.page() == 1 && second.pages() == 2 && second.total() == 50 && second.entries().size() == 20);
        check(java.util.Collections.disjoint(result.entries(), second.entries()));
        var combined = new ArrayList<>(result.entries());
        combined.addAll(second.entries());
        check(new java.util.HashSet<>(combined).equals(new java.util.HashSet<>(many)));
        check(paged.search("test", Integer.MAX_VALUE).equals(second));
        check(paged.search("test", Integer.MIN_VALUE).equals(result));
        check(paged.search("missing", 100).page() == 0 && paged.search("missing", 100).pages() == 1);
        check(index.search("ef @xpar", 1).entries().equals(List.of(a)));
        var reversed = new ArrayList<>(many);
        java.util.Collections.reverse(reversed);
        check(new LocalAssetIndex(reversed).search("test", 1).equals(second));
        check(index.search("XPAR:EF").entries().equals(List.of(a)));
        check(index.search("xbru:ef").entries().equals(List.of(b)));
        check(index.search("XPAR:E").total() == 0);
        check(index.search("XNYS:EF").total() == 0);
        check(index.search("XPAR:EF @XBRU").total() == 0);
        var ambiguous = new LocalAssetIndex.Entry("Énergie fictive", "EF", "XPAR", "FR0000000002", "456");
        var forward = new LocalAssetIndex(List.of(a, ambiguous));
        var reverse = new LocalAssetIndex(List.of(ambiguous, a));
        check(forward.search("XPAR:EF").entries().equals(List.of(a, ambiguous)));
        check(reverse.search("XPAR:EF").entries().equals(forward.search("XPAR:EF").entries()));
        var colonName = new LocalAssetIndex.Entry("Test: société", "TS", "XPAR", "", "");
        check(new LocalAssetIndex(List.of(colonName)).search("Test: société").total() == 1);
        check(index.analysisKey(a).equals("XPAR:EF"));
        check(index.analysisKey(b).equals("XBRU:EF"));
        check(forward.analysisKey(a).isEmpty() && forward.analysisKey(ambiguous).isEmpty());
        check(reverse.analysisKey(a).isEmpty() && reverse.analysisKey(ambiguous).isEmpty());
        check(forward.search("FR0000000001").entries().equals(List.of(a))
                && forward.analysisKey(a).isEmpty());
        var lower = new LocalAssetIndex.Entry("Autre identité", "ef", "xpar", "", "");
        var caseCollision = new LocalAssetIndex(List.of(a, lower));
        check(caseCollision.analysisKey(a).isEmpty() && caseCollision.analysisKey(lower).isEmpty());
        var triple = new LocalAssetIndex(List.of(a, ambiguous, lower, b));
        check(triple.analysisKey(a).isEmpty() && triple.analysisKey(ambiguous).isEmpty()
                && triple.analysisKey(lower).isEmpty() && triple.analysisKey(b).equals("XBRU:EF"));
        check(index.analysisKey(ambiguous).isEmpty() && index.analysisKey(null).isEmpty());
        var invalidKey = new LocalAssetIndex.Entry("Test", "A:B", "XPAR", "", "");
        check(new LocalAssetIndex(List.of(invalidKey)).analysisKey(invalidKey).isEmpty());
        // A CIK identifies an issuer, not one listing: preserve all matches.
        check(index.search("CIK=123").entries().equals(List.of(b, a)));
        check(index.search("cik=0000000123 @XPAR").entries().equals(List.of(a)));
        check(index.search("cik=123 @XNYS").total() == 0);
        check(index.search("cik=12").total() == 0);
        check(index.search("cik=0").total() == 0);
        check(index.search("cik=00000000000").total() == 0);
        check(index.search("cik=+123").total() == 0);
        check(index.search("cik=").total() == 0);
        var padded = new LocalAssetIndex.Entry("Autre action", "AB", "XNAS", "", "0000000123");
        var numericTicker = new LocalAssetIndex.Entry("Ticker numérique", "123", "XNAS", "", "456");
        var issuerIndex = new LocalAssetIndex(List.of(a, b, padded, numericTicker));
        check(issuerIndex.search("CIK=123").total() == 3);
        check(issuerIndex.search("123").entries().equals(List.of(numericTicker)));
        check(forward.search("CIK=123").entries().equals(List.of(a))
                && forward.analysisKey(a).isEmpty());
        check(issuerIndex.search("CIK=0000000123 @XNAS").entries().equals(List.of(padded)));
        var fullRows = new ArrayList<LocalAssetIndex.Entry>();
        for (int i = 0; i < LocalAssetIndex.MAX_ENTRIES; i++)
            fullRows.add(new LocalAssetIndex.Entry("Full fixture " + i, "F" + i, "X", "", ""));
        var full = new LocalAssetIndex(fullRows);
        var fullFirst = full.search("full fixture", 0);
        var fullLast = full.search("full fixture", Integer.MAX_VALUE);
        check(fullFirst.total() == 20_000 && fullFirst.pages() == 667 && fullFirst.entries().size() == 30);
        check(fullLast.page() == 666 && fullLast.entries().size() == 20 && fullLast.total() == 20_000);
        check(java.util.Collections.disjoint(fullFirst.entries(), fullLast.entries()));
        check(full.search("full fixture", 665).entries().size() == 30);
        System.out.println("Local asset index: existing, pagination and full-capacity checks passed");
    }
}
