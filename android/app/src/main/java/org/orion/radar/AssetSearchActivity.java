package org.orion.radar;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;

import java.io.IOException;
import java.util.List;

public final class AssetSearchActivity extends Activity {
    private EditText name;
    private Button submit;
    private LinearLayout results;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView heading = label(content, "Recherche d’actifs par nom");
        heading.setTextSize(24);
        label(content, "Le nom recherché est envoyé à Wikidata. Les correspondances et identifiants sont indicatifs. "
                + "Confirmez la place et le titre auprès d’une source officielle.");
        name = new EditText(this);
        name.setHint("Ex. Toyota");
        name.setSingleLine();
        name.setFilters(new InputFilter[] { new InputFilter.LengthFilter(100) });
        name.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        name.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            search();
            return true;
        });
        content.addView(name);
        submit = new Button(this);
        submit.setText("Rechercher dans Wikidata");
        submit.setOnClickListener(v -> search());
        content.addView(submit);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);
        scroll.addView(content);
        setContentView(scroll);
    }

    private void search() {
        if (!submit.isEnabled()) return;
        String query = name.getText().toString().trim();
        if (query.isEmpty()) {
            name.setError("Saisissez un nom");
            return;
        }
        submit.setEnabled(false);
        results.removeAllViews();
        label(results, "Recherche…");
        new Thread(() -> {
            List<WikidataAssets.Match> matches;
            try {
                matches = WikidataAssets.search(query);
            } catch (IOException | JSONException e) {
                matches = null;
            }
            List<WikidataAssets.Match> found = matches;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                submit.setEnabled(true);
                showMatches(found);
            });
        }, "orion-asset-search").start();
    }

    private void showMatches(List<WikidataAssets.Match> matches) {
        results.removeAllViews();
        if (matches == null || matches.isEmpty()) {
            label(results, matches == null ? "Wikidata indisponible. Réessayez plus tard." : "Aucune correspondance.");
            return;
        }
        for (WikidataAssets.Match match : matches) {
            WikidataAssets.Identity identity = match.identity();
            StringBuilder details = new StringBuilder(identity.label()).append(" · ").append(identity.id());
            if (!identity.description().isEmpty()) details.append("\n").append(identity.description());
            if (!match.hasListingMetadata()) details.append("\nCotation non documentée dans ce résultat.");
            if (!match.tickers().isEmpty()) details.append("\nSymboles : ").append(String.join(", ", match.tickers()));
            if (!match.isins().isEmpty()) details.append("\nISIN : ").append(String.join(", ", match.isins()));
            if (!match.exchanges().isEmpty()) details.append("\nMarchés (Wikidata) : ").append(String.join(", ", match.exchanges()));
            label(results, details.toString());
            Button source = new Button(this);
            source.setText("Voir la fiche " + identity.id());
            source.setOnClickListener(v -> {
                Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.wikidata.org/wiki/" + identity.id()));
                try {
                    startActivity(link);
                } catch (ActivityNotFoundException e) {
                    label(results, "Aucun navigateur disponible.");
                }
            });
            results.addView(source);
        }
    }

    private TextView label(LinearLayout content, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        content.addView(view);
        return view;
    }
}
