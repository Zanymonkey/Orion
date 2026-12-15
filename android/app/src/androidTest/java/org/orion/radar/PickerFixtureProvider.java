package org.orion.radar;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Test-only local SAF provider exposing exactly one synthetic read-only fixture. */
public final class PickerFixtureProvider extends DocumentsProvider {
    static final String TITLE = "ORION test documents";
    static final String FILE = "orion-picker-fixture.json";
    private static final String DIRECTORY = "fixtures";
    private static final String MIME = "application/json";
    private static final String[] ROOT_COLUMNS = {Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE, Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_MIME_TYPES};
    private static final String[] DOCUMENT_COLUMNS = {Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED};

    @Override public boolean onCreate() { return true; }

    @Override public Cursor queryRoots(String[] projection) {
        MatrixCursor cursor = new MatrixCursor(projection == null ? ROOT_COLUMNS : projection);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : cursor.getColumnNames()) row.add(switch (column) {
            case Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID -> DIRECTORY;
            case Root.COLUMN_TITLE -> TITLE;
            case Root.COLUMN_FLAGS -> Root.FLAG_LOCAL_ONLY;
            case Root.COLUMN_ICON -> android.R.drawable.ic_menu_save;
            case Root.COLUMN_MIME_TYPES -> MIME;
            default -> null;
        });
        return cursor;
    }

    private static Cursor document(String id, String[] projection) throws FileNotFoundException {
        boolean dir = DIRECTORY.equals(id);
        if (!dir && !FILE.equals(id)) throw new FileNotFoundException("Unknown test document");
        MatrixCursor cursor = new MatrixCursor(projection == null ? DOCUMENT_COLUMNS : projection);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : cursor.getColumnNames()) row.add(switch (column) {
            case Document.COLUMN_DOCUMENT_ID -> id;
            case Document.COLUMN_DISPLAY_NAME -> dir ? "Synthetic history fixtures" : FILE;
            case Document.COLUMN_MIME_TYPE -> dir ? Document.MIME_TYPE_DIR : MIME;
            case Document.COLUMN_FLAGS -> 0;
            default -> null;
        });
        return cursor;
    }

    @Override public Cursor queryDocument(String id, String[] projection) throws FileNotFoundException {
        return document(id, projection);
    }

    @Override public Cursor queryChildDocuments(String parent, String[] projection, String order)
            throws FileNotFoundException {
        if (!DIRECTORY.equals(parent)) throw new FileNotFoundException("Unknown test directory");
        return document(FILE, projection);
    }

    @Override public ParcelFileDescriptor openDocument(String id, String mode, CancellationSignal cancellation)
            throws FileNotFoundException {
        if (!FILE.equals(id) || !"r".equals(mode)) throw new FileNotFoundException("Read-only test document");
        if (cancellation != null) cancellation.throwIfCanceled();
        File temp = null;
        try (var input = getContext().getAssets().open("twse-synthetic-export.json")) {
            temp = File.createTempFile("orion-picker-", ".json", getContext().getCacheDir());
            Files.copy(input, temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (cancellation != null) cancellation.throwIfCanceled();
            return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (IOException e) {
            throw new FileNotFoundException("Synthetic fixture unavailable");
        } finally {
            if (temp != null) temp.delete();
        }
    }
}
