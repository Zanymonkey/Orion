package org.orion.radar;
import java.util.List;

final class MixedSearchCheck {
    private static int count;
    private static void check(boolean ok) { if (!ok) throw new AssertionError("check " + (count + 1)); count++; }
    public static void main(String[] args) {
        var a = new LocalAssetIndex.Entry("Énergie fictive", "EF", "XPAR", "FR0000000001", "123");
        var b = new LocalAssetIndex.Entry("Énergie fictive", "EF", "XBRU", "FR0000000001", "123");
        var c = new LocalAssetIndex.Entry("Autre énergie", "AE", "XPAR", "", "");
        var index = new LocalAssetIndex(List.of(a, b, c));
        check(index.search("énergie EF").entries().equals(List.of(b, a)));
        check(index.search("EF fictive @XPAR").entries().equals(List.of(a)));
        check(index.search("fictive FR0000000001").entries().equals(List.of(b, a)));
        check(index.search("énergie XBRU:EF").entries().equals(List.of(b)));
        check(index.search("fictive XPAR:EF @XBRU").total() == 0);
        check(index.search("fictive FR000000000").total() == 0);
        check(index.search("fictive EF inconnu").total() == 0);
        check(index.search("énergie 123").total() == 0);
        check(index.search("CIK=123").entries().equals(List.of(b, a)));
        check(index.search("fictive energie").entries().equals(List.of(b, a)));
        check(index.search("énergie AE").entries().equals(List.of(c)));
        var exact = new LocalAssetIndex.Entry("Énergie EF", "ZZ", "XNAS", "", "");
        var ranked = new LocalAssetIndex(List.of(a, b, exact));
        check(ranked.search("énergie EF").entries().equals(List.of(exact, b, a)));
        var conflict = new LocalAssetIndex.Entry("Autre identité", "EF", "XPAR", "", "");
        var ambiguous = new LocalAssetIndex(List.of(a, b, conflict));
        check(ambiguous.search("fictive EF @XPAR").entries().equals(List.of(a)));
        check(ambiguous.analysisKey(a).isEmpty());
        var multi = new LocalAssetIndex.Entry("Fiction Alpha", "FA", "NYSE American", "", "");
        var otherMarket = new LocalAssetIndex.Entry("Fiction Alpha", "FA", "NYSE", "", "");
        var multiIndex = new LocalAssetIndex(List.of(multi, otherMarket));
        check(multiIndex.search("Fiction NYSE American:FA").entries().equals(List.of(multi)));
        check(multiIndex.search("NYSE American:FA Alpha").entries().equals(List.of(multi)));
        check(multiIndex.search("Fiction NYSE American:FA Alpha").entries().equals(List.of(multi)));
        check(multiIndex.search("Fiction NYSE American:FA @NYSE American").entries().equals(List.of(multi)));
        check(multiIndex.search("Fiction NYSE American:FA @NYSE").total() == 0);
        check(multiIndex.search("Fiction American:FA").total() == 0);
        check(multiIndex.search("Fiction XNYSE American:FA").total() == 0);
        check(multiIndex.search("Fiction NYSE American:FAX").total() == 0);
        check(multiIndex.search("Fiction NYSE American:FA unknown").total() == 0);
        check(multiIndex.search("NYSE American:FA").entries().equals(List.of(multi)));
        check(multiIndex.analysisKey(multi).equals("NYSE American:FA"));
        var multiConflict = new LocalAssetIndex.Entry("Other identity", "FA", "NYSE American", "", "");
        var multiAmbiguous = new LocalAssetIndex(List.of(multi, multiConflict));
        check(multiAmbiguous.search("Fiction NYSE American:FA").entries().equals(List.of(multi)));
        check(multiAmbiguous.analysisKey(multi).isEmpty());
        System.out.println("Mixed local asset search: " + count + " checks passed");
    }
}
