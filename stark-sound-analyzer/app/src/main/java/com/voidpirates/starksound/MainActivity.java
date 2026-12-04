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
    private MeterView meter, meterRight;
    private TextView status, peak, level, bands, warning, stats;
    private volatile boolean paused = false;
    private double averageDb = -90, maxDb = -90;
    private long meterSamples = 0;
    private volatile boolean running = false;
    private AudioRecord recorder;
    private Thread worker;
    private volatile float[] spectrum = new float[31];
    private double peakHoldDb = -90;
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

    private android.graphics.drawable.GradientDrawable panel(int color, int stroke) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(22);
        d.setStroke(1, stroke); return d;
    }

    private TextView sectionTitle(String s) {
        TextView t=label(s,12,Color.rgb(160,178,190));
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        t.setLetterSpacing(0.08f); return t;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(1);
        root.setPadding(16,14,16,18);
        root.setBackgroundColor(Color.rgb(8,14,18));
        try {
            InputStream in=getAssets().open("zoro_bg.b64");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] chunk=new byte[4096]; int count;
            while((count=in.read(chunk))!=-1) out.write(chunk,0,count);
            in.close();
            byte[] imageBytes=Base64.decode(out.toByteArray(),Base64.DEFAULT);
            Bitmap bitmap=BitmapFactory.decodeByteArray(imageBytes,0,imageBytes.length);
            if(bitmap!=null){ BitmapDrawable bg=new BitmapDrawable(getResources(),bitmap); bg.setAlpha(105); root.setBackground(bg); }
        } catch(Exception ignored) { }

        TextView title=label("STARK  /  SOUND ANALYZER",21,Color.WHITE);
        title.setTypeface(null,1); root.addView(title);
        status=label("●  CHURCH AV  •  STANDBY  •  44.1 kHz",12,Color.rgb(91,220,173));
        root.addView(status);

        LinearLayout analysisRow = new LinearLayout(this);
        analysisRow.setOrientation(LinearLayout.VERTICAL);
        analysisRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout meterCard=new LinearLayout(this); meterCard.setOrientation(1);
        meterCard.setPadding(12,10,12,10);
        meterCard.setBackground(panel(0xE8172228,0x665B7880));
        meterCard.addView(sectionTitle("INPUT METER  /  DIGITAL LEVEL"));
        LinearLayout meterRow = new LinearLayout(this);
        meterRow.setOrientation(LinearLayout.HORIZONTAL);
        meter = new MeterView(this, "LEFT");
        meterRight = new MeterView(this, "RIGHT");
        LinearLayout.LayoutParams meterSide = new LinearLayout.LayoutParams(0, 220, 1f);
        meterSide.setMargins(3, 0, 3, 0);
        meterRow.addView(meter, meterSide);
        LinearLayout.LayoutParams meterSideRight = new LinearLayout.LayoutParams(0, 220, 1f);
        meterSideRight.setMargins(3, 0, 3, 0);
        meterRow.addView(meterRight, meterSideRight);
        meterCard.addView(meterRow);
        stats=label("AVG --.-   MAX --.- dBFS",10,Color.WHITE);
        stats.setTypeface(null,1); meterCard.addView(stats);
        LinearLayout.LayoutParams meterPanelParams = new LinearLayout.LayoutParams(-1, 300);
        meterPanelParams.setMargins(0, 0, 0, 10);
        analysisRow.addView(meterCard, meterPanelParams);

        LinearLayout spectrumCard=new LinearLayout(this); spectrumCard.setOrientation(1);
        spectrumCard.setPadding(12,10,12,10);
        spectrumCard.setBackground(panel(0xE8171725,0x665F4A7D));
        spectrumCard.addView(sectionTitle("REAL-TIME FREQUENCY ANALYSIS"));
        visualizer=new AnalyzerView(this);
        spectrumCard.addView(visualizer,new LinearLayout.LayoutParams(-1,130));
        LinearLayout.LayoutParams spectrumPanelParams = new LinearLayout.LayoutParams(-1, 180);
        spectrumPanelParams.setMargins(0, 0, 0, 0);
        analysisRow.addView(spectrumCard, spectrumPanelParams);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
        cp.setMargins(0,14,0,10); root.addView(analysisRow,cp);

        LinearLayout dataCard=new LinearLayout(this); dataCard.setOrientation(1);
        dataCard.setPadding(12,8,12,8);
        dataCard.setBackground(panel(0xE8172228,0x665B7880));
        peak=label("DOMINANT FREQUENCY     -- Hz",15,Color.WHITE); dataCard.addView(peak);
        level=label("CURRENT INPUT             -- dBFS",15,Color.WHITE); dataCard.addView(level);
        bands=label("LOW  --     MID  --     HIGH  --",14,Color.rgb(190,170,255)); dataCard.addView(bands);
        warning=label("FEEDBACK WATCH  •  INACTIVE",13,Color.rgb(91,220,173)); dataCard.addView(warning);
        TextView note=label("dBFS is a relative digital reading, not calibrated acoustic SPL.",10,Color.LTGRAY);
        dataCard.addView(note);
        cp=new LinearLayout.LayoutParams(-1,-2); cp.setMargins(0,0,0,12); root.addView(dataCard,cp);

        Button start=new Button(this); start.setText("START ANALYSIS");
        start.setTextColor(Color.WHITE); start.setAllCaps(false);
        start.setBackground(panel(0xFF087F72,0xFF40D7B8));
        start.setOnClickListener(v -> startAnalysis()); root.addView(start,buttonParams());
        Button pause=new Button(this); pause.setText("PAUSE  /  RESUME");
        pause.setTextColor(Color.WHITE); pause.setAllCaps(false);
        pause.setBackground(panel(0xFF263640,0xFF526B77));
        pause.setOnClickListener(v -> { paused=!paused; status.setText(paused?"Ⅱ  ANALYSIS PAUSED":"●  LIVE INPUT  •  44.1 kHz"); });
        root.addView(pause,buttonParams());
        Button reset=new Button(this); reset.setText("RESET PEAK / AVERAGE");
        reset.setTextColor(Color.WHITE); reset.setAllCaps(false);
        reset.setBackground(panel(0xFF263640,0xFF526B77));
        reset.setOnClickListener(v -> { averageDb=-90; maxDb=-90; peakHoldDb=-90; meterSamples=0; stats.setText("AVG  --.- dBFS       PEAK MAX  --.- dBFS"); meter.invalidate(); meterRight.invalidate(); });
        root.addView(reset,buttonParams());
        Button stop=new Button(this); stop.setText("STOP INPUT");
        stop.setTextColor(Color.WHITE); stop.setAllCaps(false);
        stop.setBackground(panel(0xFF492D35,0xFF9A5965));
        stop.setOnClickListener(v -> stopAnalysis()); root.addView(stop,buttonParams());

        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.setFillViewport(true); scroll.setClipToPadding(false);
        scroll.addView(root); setContentView(scroll);
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,56);
        p.setMargins(0,4,0,5); return p;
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
                double sum=0, samplePeak=0; double[] re=new double[n],im=new double[n];
                for(int i=0;i<n;i++){
                    double x=(i<got?buf[i]/32768.0:0); sum+=x*x;
                    samplePeak=Math.max(samplePeak,Math.abs(x));
                    re[i]=x*(0.5-0.5*Math.cos(2*Math.PI*i/(n-1)));
                }
                dbfs=20*Math.log10(Math.sqrt(sum/Math.max(1,got))+1e-9);
                final double samplePeakDb=20*Math.log10(samplePeak+1e-9);
                fft(re,im);
                float[] bins=new float[31]; double[] bandMax=new double[31];
                double max=0; int maxI=0;
                double l=0,m=0,h=0;
                for(int i=1;i<n/2;i++){
                    double mag=Math.sqrt(re[i]*re[i]+im[i]*im[i])/(n/2);
                    double hz=i*sr/(double)n;
                    if(mag>max){max=mag;maxI=i;}
                    if(hz<250)l+=mag;else if(hz<4000)m+=mag;else h+=mag;
                    if(hz>=20 && hz<=20000){
                        int bi=(int)(Math.log(hz/20.0)/Math.log(1000.0)*31.0);
                        if(bi>=0&&bi<31)bandMax[bi]=Math.max(bandMax[bi],mag);
                    }
                }
                for(int b=0;b<31;b++){
                    double bandDb=20*Math.log10(bandMax[b]*2.0+1e-9);
                    bins[b]=(float)Math.max(0,Math.min(1,(bandDb+80.0)/80.0));
                }
                spectrum=bins; peakHz=maxI*sr/(double)n; low=l; mid=m; high=h;
                final double d=Math.max(-90,Math.min(0,dbfs)), f=peakHz, lo=low, mi=mid, hi=high;
                if (!paused) runOnUiThread(() -> updateUi(d,f,lo,mi,hi,samplePeakDb));
            }
        },"StarkAudioAnalyzer");
        worker.start();
    }

    private void updateUi(double d,double hz,double l,double m,double h,double samplePeakDb){
        if (meterSamples == 0) averageDb=d; else averageDb += (d-averageDb)/(Math.min(++meterSamples,120));
        if (meterSamples == 0) meterSamples=1;
        maxDb=Math.max(maxDb,samplePeakDb);
        peakHoldDb=Math.max(samplePeakDb,peakHoldDb-0.08);
        if(stats!=null)stats.setText(String.format("AVG %.1f   PEAK %.1f dBFS",averageDb,maxDb));
        if(meter!=null){meter.setLevel(d,peakHoldDb);meter.invalidate();}
        if(meterRight!=null){meterRight.setLevel(d,peakHoldDb);meterRight.invalidate();}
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
        private float current = -90, peakHold = -90;
        private final String channelLabel;
        MeterView(Context c, String label){super(c);channelLabel=label;}
        void setLevel(double db,double hold){current=(float)Math.max(-90,Math.min(0,db));peakHold=(float)Math.max(-90,Math.min(0,hold));}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c); c.drawColor(Color.rgb(27,28,31));
            float top=34, bottom=getHeight()-35, barW=Math.min(22,getWidth()*0.28f);
            float center=getWidth()*0.56f, barLeft=center-barW/2, barRight=center+barW/2;
            p.setTextSize(10); p.setStrokeWidth(1.5f);
            for(int db=-90;db<=0;db+=10){
                float y=bottom-(db+90)/90f*(bottom-top);
                p.setColor(db>=-20?Color.rgb(255,105,105):db>=-35?Color.rgb(250,220,115):Color.rgb(225,230,235));
                p.setTextAlign(Paint.Align.RIGHT);
                c.drawText(String.valueOf(db),barLeft-5,y+4,p);
                p.setTextAlign(Paint.Align.LEFT);
                c.drawLine(barLeft-3,y,barLeft-1,y,p);
                c.drawLine(barRight+1,y,barRight+3,y,p);
            }
            float levelY=bottom-(current+90)/90f*(bottom-top);
            float holdY=bottom-(peakHold+90)/90f*(bottom-top);
            p.setColor(Color.WHITE); p.setStrokeWidth(3); c.drawLine(barLeft-5,holdY,barRight+5,holdY,p);
            p.setColor(Color.rgb(48,220,197)); c.drawRect(barLeft,bottom,barRight,levelY,p);
            p.setShader(new android.graphics.LinearGradient(0,top,0,bottom,
                new int[]{Color.rgb(255,100,100),Color.rgb(255,225,120),Color.rgb(48,220,197)},
                new float[]{0f,0.38f,0.72f},android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(barLeft,top,barRight,bottom,p); p.setShader(null);
            p.setColor(Color.WHITE); p.setTextSize(14);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(12); c.drawText(channelLabel, center, 19, p);
            p.setTextSize(11);
            c.drawText(String.format(java.util.Locale.US,"%.1f",current), center, getHeight()-10, p);
        }
    }

    class AnalyzerView extends View{
        Paint p=new Paint(3); AnalyzerView(Context c){super(c);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.rgb(15,11,30));
            float[] a=spectrum;float gap=5,bw=(getWidth()-gap*(a.length+1))/a.length;
            p.setColor(Color.rgb(169,112,255));
            for(int i=0;i<a.length;i++){float h=a[i]*(getHeight()-35),x=gap+i*(bw+gap);
                c.drawRoundRect(new RectF(x,getHeight()-h-10,x+bw,getHeight()-10),5,5,p);}
            p.setColor(Color.rgb(175,145,220));p.setTextSize(12);c.drawText("31-BAND RTA  •  LIVE",10,18,p);
        }
    }
}
