package org.orion.radar;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.HashSet;
import org.json.JSONException;
import org.json.JSONObject;

/** Validate a bounded public JSON envelope before the existing domain parsers. */
final class PublicFeedJson {
    private static final int MAX_DEPTH = 32;
    private PublicFeedJson() {}

    static JSONObject parse(String json) throws IOException, JSONException {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setLenient(false);
            if (reader.peek() != JsonToken.BEGIN_OBJECT)
                throw new IOException("Public feed is not an object");
            value(reader, 1);
            if (reader.peek() != JsonToken.END_DOCUMENT)
                throw new IOException("Trailing public feed content");
        }
        // Preserve the established JSONObject numeric and null representation.
        return new JSONObject(json);
    }

    private static void value(JsonReader reader, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("Public feed nesting limit");
        switch (reader.peek()) {
            case BEGIN_OBJECT:
                reader.beginObject();
                HashSet<String> names = new HashSet<>();
                while (reader.hasNext()) {
                    if (!names.add(reader.nextName()))
                        throw new IOException("Duplicate public feed field");
                    value(reader, depth + 1);
                }
                reader.endObject();
                break;
            case BEGIN_ARRAY:
                reader.beginArray();
                while (reader.hasNext()) value(reader, depth + 1);
                reader.endArray();
                break;
            case STRING:
            case NUMBER:
                reader.nextString();
                break;
            case BOOLEAN:
                reader.nextBoolean();
                break;
            case NULL:
                reader.nextNull();
                break;
            default:
                throw new IOException("Invalid public feed value");
        }
    }
}
