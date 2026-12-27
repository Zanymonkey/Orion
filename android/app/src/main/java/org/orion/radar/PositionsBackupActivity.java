package org.orion.radar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class PositionsBackupActivity extends Activity {
    private static final int EXPORT = 61, IMPORT = 62, VERIFY = 63;
    private static final String MIME = "application/octet-stream";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private PositionBook book;
    private Button export, restore, verify;
    private TextView status;
    private byte[] pendingExport;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        book = new PositionBook(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(inset, inset, inset, inset);
        TextView detail = new TextView(this);
        detail.setText("Sauvegarde chiffrée des positions, sans envoi par ORION. Choisis l’emplacement du fichier. "
                + "Conserve la phrase secrète à part : elle n’est ni enregistrée ni récupérable.");
        content.addView(detail);
        export = new Button(this);
        export.setText("Exporter les positions chiffrées");
        export.setOnClickListener(v -> askPassword(true, this::prepareExport));
        content.addView(export);
        restore = new Button(this);
        restore.setText("Restaurer sans écraser les positions");
        restore.setOnClickListener(v -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORT));
        content.addView(restore);
        verify = new Button(this);
        verify.setText("Vérifier une sauvegarde sans restauration");
        verify.setOnClickListener(v -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), VERIFY));
        content.addView(verify);
        status = new TextView(this);
        content.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        setContentView(scroll);
    }

    private void pick(Intent intent, int request) {
        try { startActivityForResult(intent, request); }
        catch (ActivityNotFoundException e) {
            clearPending();
            busy(false);
            status.setText("Sélecteur de fichiers indisponible.");
        }
    }

    private void busy(boolean busy) {
        export.setEnabled(!busy);
        restore.setEnabled(!busy);
        verify.setEnabled(!busy);
    }

    private EditText passwordField(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setFilters(new InputFilter[] { new InputFilter.LengthFilter(256) });
        return field;
    }

    private void askPassword(boolean confirmation, Consumer<char[]> then) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText secret = passwordField("Phrase secrète (12 caractères minimum)");
        form.addView(secret);
        EditText repeat = confirmation ? passwordField("Confirmer la phrase secrète") : null;
        if (repeat != null) form.addView(repeat);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Sauvegarde ORION")
                .setView(form).setNegativeButton("Annuler", null).setPositiveButton("Continuer", null).create();
        dialog.setOnDismissListener(ignored -> {
            secret.getText().clear();
            if (repeat != null) repeat.getText().clear();
        });
        dialog.show();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int length = secret.length();
            if (length < 12) { secret.setError("12 caractères minimum"); return; }
            char[] password = new char[length];
            secret.getText().getChars(0, length, password, 0);
            if (repeat != null) {
                char[] again = new char[repeat.length()];
                repeat.getText().getChars(0, again.length, again, 0);
                boolean same = Arrays.equals(password, again);
                Arrays.fill(again, '\0');
                if (!same) {
                    Arrays.fill(password, '\0');
                    repeat.setError("La confirmation ne correspond pas");
                    return;
                }
            }
            dialog.dismiss();
            then.accept(password);
        });
    }

    private void prepareExport(char[] password) {
        busy(true);
        status.setText("Chiffrement en cours…");
        worker.execute(() -> {
            byte[] plain = null, cipher = null;
            try {
                plain = book.exportPositions().toString().getBytes(StandardCharsets.UTF_8);
                cipher = PositionBackupCrypto.encrypt(plain, password);
            } catch (Exception ignored) {
                // Storage and parser errors can include private details.
            } finally {
                Arrays.fill(password, '\0');
                if (plain != null) Arrays.fill(plain, (byte) 0);
            }
            byte[] built = cipher;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                if (built == null) {
                    status.setText("Impossible de créer la sauvegarde.");
                    busy(false);
                    return;
                }
                pendingExport = built;
                pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(MIME)
                        .putExtra(Intent.EXTRA_TITLE, "ORION-positions.orionb"), EXPORT);
            });
        });
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMPORT && requestCode != EXPORT && requestCode != VERIFY) return;
        Uri uri = data == null ? null : data.getData();
        if (resultCode != RESULT_OK || uri == null || !"content".equals(uri.getScheme())) {
            clearPending();
            busy(false);
            status.setText("Opération annulée.");
            return;
        }
        if (requestCode == EXPORT) writeExport(uri);
        else askPassword(false, password -> readBackup(uri, password, requestCode == VERIFY));
    }

    private void writeExport(Uri uri) {
        byte[] encrypted = pendingExport;
        pendingExport = null;
        if (encrypted == null) {
            status.setText("Relance l’export dans cet écran.");
            busy(false);
            return;
        }
        worker.execute(() -> {
            try {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IllegalStateException();
                    out.write(encrypted);
                    out.flush();
                } catch (Exception ignored) {
                    done("Échec d’écriture. Ce fichier n’est pas une sauvegarde utilisable.");
                    return;
                }
                boolean matches;
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    matches = PositionBackupCrypto.matchesWritten(input, encrypted);
                } catch (Exception ignored) {
                    matches = false;
                }
                done(matches ? "Sauvegarde chiffrée enregistrée et relue à l’identique. Restauration non testée."
                        : "Écriture terminée, mais relecture non confirmée. Ne te fie pas à ce fichier seul.");
            } finally {
                Arrays.fill(encrypted, (byte) 0);
            }
        });
    }

    // Shared authenticated, read-only validation for both verification and restoration.
    static List<PositionBook.Position> decodeVerifiedBackup(InputStream input, char[] password, Instant now)
            throws Exception {
        byte[] plain = null;
        try {
            plain = PositionBackupCrypto.decrypt(PositionBackupCrypto.read(input), password);
            return PositionBook.decodeBackup(plain, now);
        } finally {
            if (plain != null) Arrays.fill(plain, (byte) 0);
        }
    }

    private void readBackup(Uri uri, char[] password, boolean verifyOnly) {
        busy(true);
        status.setText("Vérification de la sauvegarde…");
        worker.execute(() -> {
            List<PositionBook.Position> decoded;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                decoded = decodeVerifiedBackup(input, password, Instant.now());
            } catch (Exception ignored) {
                done("Sauvegarde illisible, altérée ou phrase secrète incorrecte. Aucune position modifiée.");
                return;
            } finally {
                Arrays.fill(password, '\0');
            }
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy(false);
                if (verifyOnly) {
                    String result = decoded.size() + " positions vérifiées (intégrité et format).";
                    try {
                        PositionBook.BackupCoverage coverage = book.backupCoverage(decoded);
                        result += "\nComparaison avec les positions locales actuelles : "
                                + coverage.identical() + " identiques sur " + coverage.localCount()
                                + ", " + coverage.different() + " différentes, "
                                + coverage.absent() + " absentes de la sauvegarde, "
                                + coverage.backupOnly() + " uniquement dans la sauvegarde.";
                        if (coverage.localCount() == 0) result += "\nAucune position locale à comparer.";
                        else if (coverage.identical() == coverage.localCount())
                            result += "\nToutes les positions locales actuelles sont présentes à l’identique.";
                        else result += "\nCette sauvegarde ne reproduit pas toutes les positions locales actuelles.";
                    } catch (Exception ignored) {
                        result += "\nComparaison locale non confirmée.";
                    }
                    status.setText(result + "\nRien n’a été modifié. Restauration non testée.");
                    return;
                }
                previewRestore(decoded);
            });
        });
    }

    private void previewRestore(List<PositionBook.Position> decoded) {
        final PositionBook.BackupCoverage coverage;
        try {
            coverage = book.backupCoverage(decoded);
        } catch (Exception ignored) {
            status.setText("Sauvegarde vérifiée, mais positions locales illisibles. Restauration non lancée.");
            return;
        }
        String summary = coverage.backupOnly() + " à ajouter ; "
                + coverage.identical() + " déjà identiques ; "
                + coverage.different() + " différentes mais conservées ; "
                + coverage.absent() + " locales hors sauvegarde conservées.";
        if (!coverage.fitsLimit()) {
            status.setText(summary + "\nLa limite de 100 positions serait dépassée. Rien n’a été modifié.");
            return;
        }
        if (coverage.backupOnly() == 0) {
            status.setText(summary + "\nAucune position manquante à restaurer. Rien n’a été modifié.");
            return;
        }
        status.setText(summary + "\nRien n’a été modifié.");
        new AlertDialog.Builder(this).setTitle("Restaurer les positions manquantes ?")
                .setMessage(summary + "\nLes positions déjà présentes ne seront pas écrasées.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Restaurer", (dialog, which) -> applyBackup(decoded, coverage)).show();
    }

    private void applyBackup(List<PositionBook.Position> decoded, PositionBook.BackupCoverage expected) {
        try {
            // Recheck the counts on the UI thread after the confirmation dialog.
            PositionBook.BackupCoverage current = book.backupCoverage(decoded);
            if (!expected.equals(current) || !current.fitsLimit()) {
                status.setText("La couverture locale a changé. Relance la vérification. Rien n’a été modifié.");
                return;
            }
            int added = book.restoreMissing(decoded);
            status.setText(added + " ajoutées ; " + (decoded.size() - added) + " déjà présentes conservées.");
            OrionWidget.renderAll(this);
        } catch (IllegalArgumentException e) {
            status.setText("La restauration dépasserait la limite de 100 positions. Rien n’a été ajouté.");
        } catch (Exception e) {
            status.setText("Échec de la restauration. Vérifie les positions locales.");
        }
    }

    private void done(String message) {
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            status.setText(message);
            busy(false);
        });
    }

    private void clearPending() {
        if (pendingExport != null) Arrays.fill(pendingExport, (byte) 0);
        pendingExport = null;
    }

    @Override protected void onDestroy() {
        clearPending();
        worker.shutdownNow();
        super.onDestroy();
    }
}
