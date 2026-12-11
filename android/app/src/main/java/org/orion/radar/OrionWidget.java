package org.orion.radar;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
public class OrionWidget extends AppWidgetProvider {
 private static final String[] PAGES={"Radar mondial","Portefeuille","Stratégies","Alertes","Assistant"};
 private static void render(Context c,AppWidgetManager m,int id,int page){RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);v.setTextViewText(R.id.title,"ORION · "+PAGES[page]);v.setTextViewText(R.id.body,"Aucune donnée synchronisée");Intent next=new Intent(c,OrionWidget.class).setAction("org.orion.radar.NEXT").putExtra("id",id);v.setOnClickPendingIntent(R.id.next,PendingIntent.getBroadcast(c,id,next,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));m.updateAppWidget(id,v);}
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)render(c,m,id,c.getSharedPreferences("widget",0).getInt("p"+id,0));}
 @Override public void onReceive(Context c,Intent i){super.onReceive(c,i);if("org.orion.radar.NEXT".equals(i.getAction())){int id=i.getIntExtra("id",-1);if(id<0)return;android.content.SharedPreferences p=c.getSharedPreferences("widget",0);int n=(p.getInt("p"+id,0)+1)%PAGES.length;p.edit().putInt("p"+id,n).apply();render(c,AppWidgetManager.getInstance(c),id,n);}}
}