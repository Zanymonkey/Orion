package org.orion.radar;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.LinearLayout;
public class MainActivity extends Activity {
 @Override public void onCreate(Bundle b){super.onCreate(b); LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(32,64,32,32);root.setBackgroundColor(0xff101b2c);TextView title=new TextView(this);title.setText("ORION — Prototype Android");title.setTextColor(-1);title.setTextSize(24);root.addView(title);TextView status=new TextView(this);status.setText("Widget système disponible dans le sélecteur de widgets.\nAnalyse et synchronisation non intégrées.");status.setTextColor(-1);root.addView(status);setContentView(root);}
}