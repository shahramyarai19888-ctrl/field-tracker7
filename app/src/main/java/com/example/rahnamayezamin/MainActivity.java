package com.example.rahnamayezamin;

import android.Manifest;
import android.app.Activity;
import android.os.Bundle;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import java.util.Locale;

public class MainActivity extends Activity implements SensorEventListener, LocationListener {
    private LocationManager locationManager;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private float heading = 0f;
    private Location currentLocation, originLocation, targetLocation;
    private double targetDistance = 0;
    private float targetBearing = 0;
    private boolean compassVisible = true;
    private TextView status, distanceStatus, headingStatus;
    private EditText distanceInput;
    private Spinner directionSpinner, targetSpinner;
    private GridView mapView;
    private CompassView compassView;
    private static final int REQ_LOCATION = 22;
    private final String[] directions = {"شمال (۰°)", "شمال شرقی (۴۵°)", "شرق (۹۰°)", "جنوب شرقی (۱۳۵°)", "جنوب (۱۸۰°)", "جنوب غربی (۲۲۵°)", "غرب (۲۷۰°)", "شمال غربی (۳۱۵°)"};
    private final float[] bearings = {0,45,90,135,180,225,270,315};
    private final String[] targets = {"طلا", "نقره", "مفرغ", "قبر", "حفره", "خونه‌سرا"};

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.rgb(32,45,54));
        getWindow().setNavigationBarColor(Color.rgb(32,45,54));
        sensorManager = (SensorManager)getSystemService(SENSOR_SERVICE);
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rotationSensor == null) rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        locationManager = (LocationManager)getSystemService(LOCATION_SERVICE);
        buildUi();
        requestGps();
    }
    private GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER); t.setTypeface(null, android.graphics.Typeface.BOLD); return t;
    }
    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(16,12,16,18); page.setBackgroundColor(Color.rgb(246,247,244));
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(page); setContentView(scroll);
        TextView title = text("راهنمای زمین ۴۰۰ × ۴۰۰ متر", 21, Color.rgb(28,48,59));
        page.addView(title, new LinearLayout.LayoutParams(-1,58));
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        distanceInput = new EditText(this); distanceInput.setSingleLine(true); distanceInput.setText("50");
        distanceInput.setHint("فاصله به متر"); distanceInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        distanceInput.setTextSize(16); distanceInput.setGravity(Gravity.CENTER); distanceInput.setBackground(bg(Color.WHITE,18));
        row.addView(distanceInput, new LinearLayout.LayoutParams(0,54,1));
        directionSpinner = new Spinner(this);
        directionSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, directions));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0,54,1); sp.setMargins(8,0,0,0); row.addView(directionSpinner,sp);
        page.addView(row);
        targetSpinner = new Spinner(this);
        targetSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, targets));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1,52); tp.setMargins(0,8,0,8); page.addView(targetSpinner,tp);
        Button mark = new Button(this); mark.setText("ثبت نقطه هدف از محل فعلی"); mark.setTextSize(15);
        mark.setTextColor(Color.WHITE); mark.setBackground(bg(Color.rgb(26,123,93),18));
        page.addView(mark,new LinearLayout.LayoutParams(-1,52));
        mark.setOnClickListener(v -> setTarget());
        LinearLayout toggleRow = new LinearLayout(this); toggleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView toggleLabel = text("نمایش قطب‌نما",15,Color.DKGRAY);
        toggleRow.addView(toggleLabel,new LinearLayout.LayoutParams(0,48,1));
        Switch toggle = new Switch(this); toggle.setChecked(true); toggleRow.addView(toggle); page.addView(toggleRow);
        compassView = new CompassView(this);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1,300); cp.setMargins(0,0,0,8); page.addView(compassView,cp);
        toggle.setOnCheckedChangeListener((button, checked) -> { compassVisible=checked; compassView.setVisibility(checked?View.VISIBLE:View.GONE); });
        headingStatus = text("جهت گوشی: --°",14,Color.rgb(40,65,82));
        page.addView(headingStatus,new LinearLayout.LayoutParams(-1,32));
        mapView = new GridView(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1,340); mp.setMargins(0,6,0,6); page.addView(mapView,mp);
        distanceStatus = text("فاصله تا هدف: هنوز هدفی ثبت نشده",16,Color.rgb(35,60,70));
        page.addView(distanceStatus,new LinearLayout.LayoutParams(-1,44));
        status = text("وضعیت GPS: در انتظار مجوز و دریافت موقعیت",13,Color.DKGRAY);
        page.addView(status,new LinearLayout.LayoutParams(-1,42));
        TextView note = text("توجه: دقت GPS گوشی معمولاً چند متر خطا دارد؛ برای دقت یک‌متری به گیرنده GNSS دقیق‌تر نیاز است.",12,Color.GRAY);
        page.addView(note,new LinearLayout.LayoutParams(-1,62));
    }
    private void requestGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        } else startGps();
    }
    private void startGps() {
        try {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last != null) onLocationChanged(last);
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,1,this);
            status.setText("وضعیت GPS: فعال؛ در حال دریافت موقعیت");
        } catch (Exception e) { status.setText("GPS در دسترس نیست: " + e.getMessage()); }
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r,p,g);
        if (r==REQ_LOCATION && g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED) startGps();
        else status.setText("برای راهنمایی مقصد، اجازه دسترسی به مکان لازم است.");
    }
    private void setTarget() {
        if (currentLocation == null) { status.setText("هنوز موقعیت GPS دریافت نشده است؛ کمی صبر کن."); return; }
        try {
            targetDistance = Double.parseDouble(distanceInput.getText().toString());
            if (targetDistance < 0 || targetDistance > 200) { status.setText("در این نمای اولیه، فاصله باید بین صفر تا ۲۰۰ متر باشد."); return; }
            targetBearing = bearings[directionSpinner.getSelectedItemPosition()];
            originLocation = new Location(currentLocation);
            targetLocation = new Location(currentLocation);
            targetLocation.setLatitude(currentLocation.getLatitude() + (targetDistance * Math.cos(Math.toRadians(targetBearing)) / 111320.0));
            targetLocation.setLongitude(currentLocation.getLongitude() + (targetDistance * Math.sin(Math.toRadians(targetBearing)) / (111320.0 * Math.cos(Math.toRadians(currentLocation.getLatitude())))));
            mapView.invalidate(); updateTargetStatus();
            status.setText("هدف ثبت شد: " + targets[targetSpinner.getSelectedItemPosition()] + "، " + (int)targetDistance + " متر");
        } catch (Exception e) { status.setText("لطفاً فاصله معتبر وارد کن."); }
    }
    private void updateTargetStatus() {
        if (targetLocation==null || currentLocation==null) return;
        float[] result = new float[3];
        Location.distanceBetween(currentLocation.getLatitude(),currentLocation.getLongitude(),targetLocation.getLatitude(),targetLocation.getLongitude(),result);
        distanceStatus.setText(String.format(Locale.US,"فاصله تا هدف: %.1f متر | جهت هدف: %.0f°",result[0],result[1]));
        mapView.invalidate();
    }
    @Override public void onLocationChanged(Location l) { currentLocation=l; status.setText(String.format(Locale.US,"GPS: دقت تقریبی %.1f متر",l.getAccuracy())); updateTargetStatus(); }
    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType()==Sensor.TYPE_ROTATION_VECTOR) {
            float[] rot=new float[9]; SensorManager.getRotationMatrixFromVector(rot,e.values);
            float[] ori=new float[3]; SensorManager.getOrientation(rot,ori);
            heading=(float)Math.toDegrees(ori[0]); if(heading<0) heading+=360;
        } else if(e.sensor.getType()==Sensor.TYPE_MAGNETIC_FIELD) {
            heading=(float)(Math.atan2(e.values[1],e.values[0])*180/Math.PI); if(heading<0)heading+=360;
        }
        compassView.invalidate(); headingStatus.setText(String.format(Locale.US,"جهت گوشی: %.0f°",heading));
    }
    @Override public void onAccuracyChanged(Sensor s,int a) {}
    @Override protected void onResume(){super.onResume(); if(rotationSensor!=null)sensorManager.registerListener(this,rotationSensor,SensorManager.SENSOR_DELAY_UI);}
    @Override protected void onPause(){super.onPause();sensorManager.unregisterListener(this); try{locationManager.removeUpdates(this);}catch(Exception ignored){}}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) { if(status!=null)status.setText("GPS گوشی خاموش است."); }
    @Override public void onStatusChanged(String p,int s,android.os.Bundle b) {}

    private class CompassView extends View {
        Paint p=new Paint(3);
        CompassView(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float cx=getWidth()/2f, cy=getHeight()/2f, r=Math.min(getWidth(),getHeight())*.43f;
            p.setColor(Color.rgb(249,247,239)); p.setStyle(Paint.Style.FILL); c.drawCircle(cx,cy,r+8,p);
            p.setColor(Color.rgb(48,57,61));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.6f);c.drawCircle(cx,cy,r,p);
            for(int i=0;i<360;i++){
                double a=Math.toRadians(i-90);
                float inner=r-(i%10==0?17:(i%5==0?11:6));
                p.setStrokeWidth(i%10==0?2.2f:1f);
                c.drawLine(cx+(float)Math.cos(a)*inner,cy+(float)Math.sin(a)*inner,cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,p);
                if(i%10==0){ p.setStyle(Paint.Style.FILL);p.setTextSize(10);p.setTextAlign(Paint.Align.CENTER); c.drawText(toFa(i),cx+(float)Math.cos(a)*(r-29),cy+(float)Math.sin(a)*(r-29)+4,p);p.setStyle(Paint.Style.STROKE); }
            }
            drawLabel(c,cx,cy-r+32,"ش",Color.RED,19);
            drawLabel(c,cx+r-30,cy,"خ",Color.BLACK,19);
            drawLabel(c,cx,cy+r-24,"ج",Color.BLUE,19);
            drawLabel(c,cx-r+30,cy,"غ",Color.BLACK,19);
            c.save();c.rotate(heading,cx,cy);
            p.setStyle(Paint.Style.FILL);p.setColor(Color.RED);
            Path needle=new Path();needle.moveTo(cx,cy-r+38);needle.lineTo(cx-7,cy+4);needle.lineTo(cx+7,cy+4);needle.close();c.drawPath(needle,p);
            p.setColor(Color.rgb(75,125,175));Path tail=new Path();tail.moveTo(cx,cy+r-38);tail.lineTo(cx-6,cy-3);tail.lineTo(cx+6,cy-3);tail.close();c.drawPath(tail,p);
            c.restore();
            // Green pointer indicates the bearing from the current position to the saved target.
            if (targetLocation != null) {
                c.save(); c.rotate(targetBearing, cx, cy);
                p.setStyle(Paint.Style.FILL); p.setColor(Color.rgb(25,150,85));
                Path targetNeedle = new Path();
                targetNeedle.moveTo(cx, cy-r+42); targetNeedle.lineTo(cx-5, cy+12); targetNeedle.lineTo(cx+5, cy+12);
                targetNeedle.close(); c.drawPath(targetNeedle,p);
                c.restore();
            }
            p.setColor(Color.DKGRAY);c.drawCircle(cx,cy,4,p);
            p.setTextAlign(Paint.Align.CENTER);p.setTextSize(13);p.setStyle(Paint.Style.FILL);p.setColor(Color.DKGRAY);
            c.drawText(String.format(Locale.US,"%.0f°",heading),cx,cy+r+20,p);
        }
        private void drawLabel(Canvas c,float x,float y,String s,int color,float size){p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);c.drawText(s,x,y+size/3,p);}
    }
    private String toFa(int n) { String s=String.valueOf(n); StringBuilder b=new StringBuilder(); for(char ch:s.toCharArray()) b.append(ch>='0'&&ch<='9'?(char)('۰'+ch-'0'):ch); return b.toString(); }
    private class GridView extends View {
        Paint p=new Paint(3);
        GridView(Context c){super(c);setBackground(bg(Color.WHITE,12));}
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w=getWidth(),h=getHeight(),size=Math.min(w,h)-24, left=(w-size)/2, top=(h-size)/2, cell=size/400f;
            for(int i=0;i<=400;i++){
                float x=left+i*cell,y=top+i*cell;
                if(i%10==0){p.setStrokeWidth(1f);p.setColor(Color.rgb(145,160,150));} else {p.setStrokeWidth(.45f);p.setColor(Color.rgb(220,225,220));}
                c.drawLine(x,top,x,top+size,p); c.drawLine(left,y,left+size,y,p);
            }
            p.setColor(Color.DKGRAY);p.setTextSize(12);p.setTextAlign(Paint.Align.CENTER); c.drawText("شمال ↑",w/2,top-5,p);
            float ox=w/2, oy=h/2;
            p.setColor(Color.rgb(30,110,190));p.setStyle(Paint.Style.FILL);c.drawCircle(ox,oy,5,p); c.drawText("مبدأ",ox,oy+19,p);
            if(targetLocation!=null && originLocation!=null){
                float dx=(float)(targetDistance*Math.sin(Math.toRadians(targetBearing)));
                float dy=(float)(targetDistance*Math.cos(Math.toRadians(targetBearing)));
                float scale=size/400f; float tx=ox+dx*scale, ty=oy-dy*scale;
                p.setColor(Color.RED);p.setStrokeWidth(2.5f);c.drawLine(ox,oy,tx,ty,p);c.drawCircle(tx,ty,8,p);
                p.setTextSize(14);p.setTextAlign(Paint.Align.CENTER);c.drawText(targets[targetSpinner.getSelectedItemPosition()],tx,ty-12,p);
            }
            p.setStyle(Paint.Style.STROKE);p.setColor(Color.DKGRAY);p.setStrokeWidth(1.5f);c.drawRect(left,top,left+size,top+size,p);p.setStyle(Paint.Style.FILL);
        }
    }
}
