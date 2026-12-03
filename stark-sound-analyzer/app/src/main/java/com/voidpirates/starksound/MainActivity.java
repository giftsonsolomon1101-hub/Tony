package com.voidpirates.starksound;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Process;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {
    private static final int REQ_MIC = 41;
    private AnalyzerView visualizer;
    private MeterView meter;
    private TextView status, peak, level, bands, warning, stats;
    private volatile boolean paused = false;
    private double averageDb = -90, maxDb = -90;
    private long meterSamples = 0;
    private volatile boolean running = false;
    private AudioRecord recorder;
    private Thread worker;
    private volatile float[] spectrum = new float[48];
    private volatile double dbfs = -90, peakHz = 0, low = 0, mid = 0, high = 0;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.rgb(9,7,19));
        getWindow().setNavigationBarColor(Color.rgb(9,7,19));
        buildUi();
    }

    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(color); t.setGravity(Gravity.CENTER); t.setPadding(8,8,8,8); return t;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(1);
        root.setPadding(20,20,20,18); root.setBackgroundColor(Color.rgb(9,7,19));
        try {
            InputStream in=getAssets().open("zoro_bg.b64");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] chunk=new byte[4096]; int count;
            while((count=in.read(chunk))!=-1) out.write(chunk,0,count);
            in.close();
            byte[] imageBytes=Base64.decode(out.toByteArray(),Base64.DEFAULT);
            Bitmap bitmap=BitmapFactory.decodeByteArray(imageBytes,0,imageBytes.length);
            if(bitmap!=null){ BitmapDrawable bg=new BitmapDrawable(getResources(),bitmap); bg.setAlpha(135); root.setBackground(bg); }
        } catch(Exception ignored) { }
        root.addView(label("STARK  //  SOUND ANALYZER",20,Color.rgb(205,177,255)));
        status = label("CHURCH AV MODE  •  STANDBY",12,Color.rgb(120,225,170)); root.addView(status);
        meter = new MeterView(this); root.addView(meter,new LinearLayout.LayoutParams(-1,430));
        stats = label("AVERAGE  -- dBFS        MAX  -- dBFS",16,Color.WHITE); root.addView(stats);
        visualizer = new AnalyzerView(this); root.addView(visualizer,new LinearLayout.LayoutParams(-1,150));
        peak = label("PEAK FREQUENCY   -- Hz",18,Color.WHITE); root.addView(peak);
        level = label("INPUT LEVEL   -- dBFS",18,Color.WHITE); root.addView(level);
        bands = label("LOW --    MID --    HIGH --",14,Color.rgb(194,165,255)); root.addView(bands);
        warning = label("FEEDBACK WATCH: INACTIVE",14,Color.rgb(120,225,170)); root.addView(warning);
        root.addView(label("dBFS is relative digital level, not calibrated acoustic SPL.",11,Color.LTGRAY));
        Button start = new Button(this); start.setText("START LIVE ANALYSIS"); start.setOnClickListener(v -> startAnalysis()); root.addView(start);
        Button pause = new Button(this); pause.setText("PAUSE / RESUME"); pause.setOnClickListener(v -> { paused = !paused; status.setText(paused ? "● ANALYSIS PAUSED" : "● LIVE INPUT  •  44.1 kHz"); }); root.addView(pause);
        Button reset = new Button(this); reset.setText("RESET AVERAGE / MAX"); reset.setOnClickListener(v -> { averageDb=-90; maxDb=-90; meterSamples=0; if(stats!=null)stats.setText("AVERAGE  -- dBFS        MAX  -- dBFS"); if(meter!=null)meter.invalidate(); }); root.addView(reset);
        Button stop = new Button(this); stop.setText("STOP"); stop.setOnClickListener(v -> stopAnalysis()); root.addView(stop);
        setContentView(root);
    }

    private void startAnalysis() {
        if (running) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},REQ_MIC); return;
        }
        final int sr=44100,n=2048;
        int min=AudioRecord.getMinBufferSize(sr,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(min<=0){status.setText("MICROPHONE INITIALIZATION FAILED");return;}
        recorder=new AudioRecord(MediaRecorder.AudioSource.MIC,sr,AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,Math.max(min,n*2));
        if(recorder.getState()!=AudioRecord.STATE_INITIALIZED){status.setText("MICROPHONE UNAVAILABLE");recorder.release();recorder=null;return;}
        running=true; recorder.startRecording();
        status.setText("● LIVE INPUT  •  44.1 kHz");
        worker=new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            short[] buf=new short[n];
            while(running){
                int got=recorder.read(buf,0,n);
                if(got<=0) continue;
                double sum=0; double[] re=new double[n],im=new double[n];
                for(int i=0;i<n;i++){
                    double x=(i<got?buf[i]/32768.0:0); sum+=x*x;
                    re[i]=x*(0.5-0.5*Math.cos(2*Math.PI*i/(n-1)));
                }
                dbfs=20*Math.log10(Math.sqrt(sum/Math.max(1,got))+1e-9);
                fft(re,im);
                float[] bins=new float[48]; double max=0; int maxI=0;
                double l=0,m=0,h=0;
                for(int i=1;i<n/2;i++){
                    double mag=Math.sqrt(re[i]*re[i]+im[i]*im[i])/(n/2);
                    double hz=i*sr/(double)n;
                    if(mag>max){max=mag;maxI=i;}
                    if(hz<250)l+=mag;else if(hz<4000)m+=mag;else h+=mag;
                    int bi=(int)(Math.log(i)/Math.log(n/2)*48);
                    if(bi>=0&&bi<48)bins[bi]=Math.max(bins[bi],(float)Math.min(1,mag*18));
                }
                spectrum=bins; peakHz=maxI*sr/(double)n; low=l; mid=m; high=h;
                final double d=Math.max(-90,Math.min(0,dbfs)), f=peakHz, lo=low, mi=mid, hi=high;
                if (!paused) runOnUiThread(() -> updateUi(d,f,lo,mi,hi));
            }
        },"StarkAudioAnalyzer");
        worker.start();
    }

    private void updateUi(double d,double hz,double l,double m,double h){
        if (meterSamples == 0) averageDb=d; else averageDb += (d-averageDb)/(Math.min(++meterSamples,120));
        if (meterSamples == 0) meterSamples=1;
        maxDb=Math.max(maxDb,d);
        if(stats!=null)stats.setText(String.format("AVERAGE  %.1f dBFS        MAX  %.1f dBFS",averageDb,maxDb));
        if(meter!=null){meter.setLevel(d);meter.invalidate();}
        peak.setText(String.format("PEAK FREQUENCY   %.0f Hz",hz));
        level.setText(String.format("INPUT LEVEL   %.1f dBFS",d));
        bands.setText(String.format("LOW %.2f    MID %.2f    HIGH %.2f",l,m,h));
        boolean alert=hz>500&&hz<5000&&d>-24;
        warning.setText(alert?"FEEDBACK WATCH: CHECK MIC / SPEAKERS":"FEEDBACK WATCH: NO STRONG PEAK ALERT");
        warning.setTextColor(alert?Color.rgb(255,170,90):Color.rgb(120,225,170));
        visualizer.invalidate();
    }

    private void stopAnalysis(){
        running=false;
        if(recorder!=null){try{recorder.stop();}catch(Exception ignored){} recorder.release();recorder=null;}
        if(status!=null)status.setText("CHURCH AV MODE  •  STOPPED");
        if(warning!=null)warning.setText("FEEDBACK WATCH: INACTIVE"); paused=false;
    }

    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==REQ_MIC&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)startAnalysis();
        else status.setText("MICROPHONE PERMISSION DENIED");
    }
    @Override protected void onDestroy(){stopAnalysis();super.onDestroy();}

    private static void fft(double[] re,double[] im){
        int n=re.length;
        for(int i=1,j=0;i<n;i++){int bit=n>>1;for(; (j&bit)!=0;bit>>=1)j^=bit;j^=bit;
            if(i<j){double t=re[i];re[i]=re[j];re[j]=t;t=im[i];im[i]=im[j];im[j]=t;}}
        for(int len=2;len<=n;len<<=1){double a=-2*Math.PI/len,wr0=Math.cos(a),wi0=Math.sin(a);
            for(int i=0;i<n;i+=len){double wr=1,wi=0;for(int j=0;j<len/2;j++){
                int u=i+j,v=i+j+len/2;double vr=re[v]*wr-im[v]*wi,vi=re[v]*wi+im[v]*wr;
                re[v]=re[u]-vr;im[v]=im[u]-vi;re[u]+=vr;im[u]+=vi;
                double nw=wr*wr0-wi*wi0;wi=wr*wi0+wi*wr0;wr=nw;}}}
    }

    class MeterView extends View {
        private final Paint p = new Paint(3);
        private float current = -90;
        MeterView(Context c){super(c);}
        void setLevel(double db){current=(float)Math.max(-90,Math.min(0,db));}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c); c.drawColor(Color.rgb(27,28,31));
            float top=38, bottom=getHeight()-24, barW=Math.min(54,getWidth()*0.12f);
            float center=getWidth()*0.48f, barLeft=center-barW/2, barRight=center+barW/2;
            p.setTextSize(15); p.setStrokeWidth(2);
            for(int db=-90;db<=0;db+=10){
                float y=bottom-(db+90)/90f*(bottom-top);
                p.setColor(db>=-20?Color.rgb(255,105,105):db>=-35?Color.rgb(250,220,115):Color.rgb(225,230,235));
                c.drawText(String.valueOf(db),center-105,y+5,p);
                c.drawLine(center-38,y,center-23,y,p);
                c.drawLine(center+23,y,center+38,y,p);
            }
            float levelY=bottom-(current+90)/90f*(bottom-top);
            p.setColor(Color.rgb(48,220,197)); c.drawRect(barLeft,bottom,barRight,levelY,p);
            p.setShader(new android.graphics.LinearGradient(0,top,0,bottom,
                new int[]{Color.rgb(255,100,100),Color.rgb(255,225,120),Color.rgb(48,220,197)},
                new float[]{0f,0.38f,0.72f},android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(barLeft,top,barRight,bottom,p); p.setShader(null);
            p.setColor(Color.WHITE); p.setTextSize(14);
            c.drawText("LIVE INPUT LEVEL  •  dBFS",18,22,p);
            p.setTextSize(18); c.drawText(String.format(java.util.Locale.US,"%.1f",current),barRight+22,Math.max(top+20,levelY),p);
        }
    }

    class AnalyzerView extends View{
        Paint p=new Paint(3); AnalyzerView(Context c){super(c);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.rgb(15,11,30));
            float[] a=spectrum;float gap=5,bw=(getWidth()-gap*(a.length+1))/a.length;
            p.setColor(Color.rgb(169,112,255));
            for(int i=0;i<a.length;i++){float h=a[i]*(getHeight()-35),x=gap+i*(bw+gap);
                c.drawRoundRect(new RectF(x,getHeight()-h-10,x+bw,getHeight()-10),5,5,p);}
            p.setColor(Color.rgb(175,145,220));p.setTextSize(22);c.drawText("LIVE FREQUENCY SPECTRUM",18,28,p);
        }
    }
}
