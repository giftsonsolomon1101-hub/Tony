package com.voidpirates.starksound;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.Intent;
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
import android.widget.EditText;
import android.widget.CheckBox;
import java.io.InputStream;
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
    private SpectrogramView spectrogramView;
    private final float[][] spectrogramHistory = new float[48][31];
    private int spectrogramWriteIndex = 0;
    private MeterView meter;
    private TextView status, peak, level, bands, warning, stats, clipStatus, soundDoctor, eqCoach;
    private EditText sessionNotes;
    private CheckBox[] missionChecks;
    private SignalView waveformView;
    private volatile float[] waveformSamples = new float[512];
    private volatile long clippedSamples = 0;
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
        meter = new MeterView(this, "INPUT");
        meterCard.addView(meter, new LinearLayout.LayoutParams(-1, 260));
        stats=label("AVG --.-   MAX --.- dBFS",10,Color.WHITE);
        stats.setTypeface(null,1); meterCard.addView(stats);
        LinearLayout.LayoutParams meterPanelParams = new LinearLayout.LayoutParams(-1, -2);
        meterPanelParams.setMargins(0, 0, 0, 10);
        analysisRow.addView(meterCard, meterPanelParams);

        LinearLayout spectrumCard=new LinearLayout(this); spectrumCard.setOrientation(1);
        spectrumCard.setPadding(12,10,12,10);
        spectrumCard.setBackground(panel(0xE8171725,0x665F4A7D));
        spectrumCard.addView(sectionTitle("REAL-TIME FREQUENCY ANALYSIS"));
        visualizer=new AnalyzerView(this);
        spectrumCard.addView(visualizer,new LinearLayout.LayoutParams(-1,210));
        LinearLayout.LayoutParams spectrumPanelParams = new LinearLayout.LayoutParams(-1, -2);
        spectrumPanelParams.setMargins(0, 0, 0, 0);
        analysisRow.addView(spectrumCard, spectrumPanelParams);

        LinearLayout spectrogramCard=new LinearLayout(this); spectrogramCard.setOrientation(1);
        spectrogramCard.setPadding(12,10,12,10);
        spectrogramCard.setBackground(panel(0xE8171725,0x665F4A7D));
        spectrogramCard.addView(sectionTitle("LIVE SPECTROGRAM  /  FREQUENCY HISTORY"));
        spectrogramView=new SpectrogramView(this);
        spectrogramCard.addView(spectrogramView,new LinearLayout.LayoutParams(-1,170));
        TextView spectrogramNote=label("TIME  →     LOW FREQUENCY  ↓  HIGH FREQUENCY  ↑",10,Color.LTGRAY);
        spectrogramCard.addView(spectrogramNote);
        LinearLayout.LayoutParams spectrogramParams=new LinearLayout.LayoutParams(-1,-2);
        spectrogramParams.setMargins(0,10,0,0);
        analysisRow.addView(spectrogramCard,spectrogramParams);

        LinearLayout scopeCard=new LinearLayout(this); scopeCard.setOrientation(1);
        scopeCard.setPadding(12,10,12,10);
        scopeCard.setBackground(panel(0xE8172228,0x665B7880));
        scopeCard.addView(sectionTitle("SIGNAL LAB  /  OSCILLOSCOPE"));
        waveformView=new SignalView(this);
        scopeCard.addView(waveformView,new LinearLayout.LayoutParams(-1,150));
        clipStatus=label("DIGITAL CLIPPING: 0 SAMPLES",12,Color.rgb(120,225,170));
        scopeCard.addView(clipStatus);
        LinearLayout.LayoutParams scopeParams=new LinearLayout.LayoutParams(-1,-2);
        scopeParams.setMargins(0,10,0,0);
        analysisRow.addView(scopeCard,scopeParams);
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

        LinearLayout doctorCard=new LinearLayout(this); doctorCard.setOrientation(1);
        doctorCard.setPadding(12,10,12,10);
        doctorCard.setBackground(panel(0xE8172228,0x665B7880));
        doctorCard.addView(sectionTitle("SOUND DOCTOR  /  LIVE CHECK"));
        soundDoctor=label("WAITING FOR LIVE AUDIO ANALYSIS",13,Color.rgb(120,225,170));
        soundDoctor.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        doctorCard.addView(soundDoctor);
        cp=new LinearLayout.LayoutParams(-1,-2); cp.setMargins(0,10,0,12); root.addView(doctorCard,cp);

        LinearLayout eqCard=new LinearLayout(this); eqCard.setOrientation(1);
        eqCard.setPadding(12,10,12,10);
        eqCard.setBackground(panel(0xE8171725,0x665F4A7D));
        eqCard.addView(sectionTitle("ADVANCED EQ COACH  /  FREQUENCY GUIDE"));
        eqCoach=label("Start analysis to identify a frequency range.",13,Color.WHITE);
        eqCoach.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        eqCard.addView(eqCoach);
        TextView eqDisclaimer=label("Listening guide only — verify by ear. This app does not control mixer EQ.",10,Color.LTGRAY);
        eqCard.addView(eqDisclaimer);
        cp=new LinearLayout.LayoutParams(-1,-2); cp.setMargins(0,0,0,12); root.addView(eqCard,cp);

        LinearLayout missionCard=new LinearLayout(this); missionCard.setOrientation(1);
        missionCard.setPadding(12,10,12,12);
        missionCard.setBackground(panel(0xE8172228,0x665B7880));
        missionCard.addView(sectionTitle("AV MISSION CONTROL  /  SERVICE READINESS"));
        TextView missionHint=label("PRE-SERVICE CHECKLIST  •  TICK EACH ITEM AFTER PHYSICAL VERIFICATION",10,Color.LTGRAY);
        missionHint.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        missionCard.addView(missionHint);
        String[] checks={
            "Microphones and batteries checked",
            "Mixer channels, mute groups and gains checked",
            "Main speakers and monitor outputs checked",
            "LED screen / presentation signal checked",
            "YouTube / streaming audio and video checked"
        };
        missionChecks=new CheckBox[checks.length];
        for(int i=0;i<checks.length;i++){
            CheckBox item=new CheckBox(this);
            item.setText(checks[i]); item.setTextColor(Color.WHITE);
            item.setTextSize(13); item.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(80,220,190)));
            missionChecks[i]=item; missionCard.addView(item);
        }
        TextView notesLabel=sectionTitle("SERVICE NOTES  /  ISSUES TO FOLLOW UP");
        missionCard.addView(notesLabel);
        sessionNotes=new EditText(this);
        sessionNotes.setTextColor(Color.WHITE); sessionNotes.setHintTextColor(Color.LTGRAY);
        sessionNotes.setHint("Example: pulpit mic intermittent; check cable before next service");
        sessionNotes.setTextSize(13); sessionNotes.setMinLines(2); sessionNotes.setGravity(Gravity.TOP|Gravity.START);
        sessionNotes.setPadding(10,8,10,8); sessionNotes.setBackground(panel(0xCC101820,0x665B7880));
        missionCard.addView(sessionNotes,new LinearLayout.LayoutParams(-1,-2));
        Button reportButton=new Button(this); reportButton.setText("GENERATE SERVICE REPORT");
        reportButton.setAllCaps(false); reportButton.setTextColor(Color.WHITE);
        reportButton.setBackground(panel(0xFF4B347A,0xFFB18BFF));
        reportButton.setOnClickListener(v -> shareSessionReport());
        missionCard.addView(reportButton,buttonParams());
        cp=new LinearLayout.LayoutParams(-1,-2); cp.setMargins(0,0,0,12); root.addView(missionCard,cp);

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
        reset.setOnClickListener(v -> { averageDb=-90; maxDb=-90; peakHoldDb=-90; meterSamples=0; clippedSamples=0; stats.setText("AVG  --.- dBFS       PEAK MAX  --.- dBFS"); if(clipStatus!=null)clipStatus.setText("DIGITAL CLIPPING: 0 SAMPLES"); meter.invalidate(); });
        root.addView(reset,buttonParams());
        Button stop=new Button(this); stop.setText("STOP INPUT");
        stop.setTextColor(Color.WHITE); stop.setAllCaps(false);
        stop.setBackground(panel(0xFF492D35,0xFF9A5965));
        stop.setOnClickListener(v -> stopAnalysis()); root.addView(stop,buttonParams());

        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.setFillViewport(true); scroll.setClipToPadding(false);
        scroll.addView(root); setContentView(scroll);
    }

    private void shareSessionReport() {
        StringBuilder report=new StringBuilder();
        String time=new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(new java.util.Date());
        report.append("STARK SOUND ANALYZER — CHURCH AV SERVICE REPORT\\n");
        report.append(time).append("\\n\\nPRE-SERVICE CHECKLIST\\n");
        int done=0;
        for(int i=0;i<missionChecks.length;i++){
            boolean checked=missionChecks[i].isChecked();
            if(checked)done++;
            report.append(checked?"[x] ":"[ ] ").append(missionChecks[i].getText()).append("\\n");
        }
        report.append("\\nCHECKLIST: ").append(done).append("/").append(missionChecks.length).append(" completed\\n");
        report.append("ANALYZER: ").append(running?(paused?"Paused":"Running"):"Stopped").append("\\n");
        report.append("LAST INPUT: ").append(String.format(java.util.Locale.US,"%.1f dBFS",dbfs)).append("\\n");
        report.append("DOMINANT FREQUENCY: ").append(String.format(java.util.Locale.US,"%.0f Hz",peakHz)).append("\\n");
        report.append("DIGITAL CLIP SAMPLES: ").append(clippedSamples).append("\\n");
        report.append("\\nSERVICE NOTES\\n").append(sessionNotes.getText().toString().trim().isEmpty()?"None recorded":sessionNotes.getText().toString().trim());
        Intent send=new Intent(Intent.ACTION_SEND);
        send.setType("text/plain"); send.putExtra(Intent.EXTRA_SUBJECT,"Church AV Service Report");
        send.putExtra(Intent.EXTRA_TEXT,report.toString());
        startActivity(Intent.createChooser(send,"Share service report"));
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,68);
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
        final AudioRecord activeRecorder=recorder;
        worker=new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            short[] buf=new short[n];
            int tonalPersistence=0;
            double previousTonalHz=0;
            try {
            while(running){
                int got=activeRecorder.read(buf,0,n);
                if(got<0){ final int error=got; if(running)runOnUiThread(() -> status.setText("AUDIO READ ERROR: "+error)); break; }
                if(got==0) continue;
                double sum=0, samplePeak=0; long clippedNow=0; double[] re=new double[n],im=new double[n];
                float[] wave=new float[512];
                for(int w=0;w<wave.length;w++){int idx=(int)((long)w*got/wave.length);wave[w]=buf[Math.min(got-1,idx)]/32768f;}
                for(int i=0;i<n;i++){
                    double x=(i<got?buf[i]/32768.0:0); sum+=x*x;
                    samplePeak=Math.max(samplePeak,Math.abs(x));
                    if(i<got && Math.abs(buf[i])>=32760) clippedNow++;
                    re[i]=x*(0.5-0.5*Math.cos(2*Math.PI*i/(n-1)));
                }
                dbfs=20*Math.log10(Math.sqrt(sum/Math.max(1,got))+1e-9);
                final double samplePeakDb=20*Math.log10(samplePeak+1e-9);
                fft(re,im);
                float[] bins=new float[31]; double[] bandMax=new double[31];
                double max=0; int maxI=0;
                double[] fftMagnitudes=new double[n/2];
                double l=0,m=0,h=0;
                for(int i=1;i<n/2;i++){
                    double mag=Math.sqrt(re[i]*re[i]+im[i]*im[i])/(n/2);
                    fftMagnitudes[i]=mag;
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
                double neighborEnergy=0; int neighborCount=0;
                for(int offset=3;offset<=10;offset++){
                    if(maxI-offset>0){neighborEnergy+=fftMagnitudes[maxI-offset];neighborCount++;}
                    if(maxI+offset<fftMagnitudes.length){neighborEnergy+=fftMagnitudes[maxI+offset];neighborCount++;}
                }
                double prominenceDb=20*Math.log10((max+1e-12)/(neighborEnergy/Math.max(1,neighborCount)+1e-12));
                double detectedHz=maxI*sr/(double)n;
                boolean narrowTone=detectedHz>=500&&detectedHz<=5000&&prominenceDb>=7.0&&dbfs>-42;
                if(narrowTone && (previousTonalHz==0 || Math.abs(detectedHz-previousTonalHz)/previousTonalHz<0.035)) tonalPersistence++;
                else tonalPersistence=narrowTone?1:0;
                previousTonalHz=narrowTone?detectedHz:0;
                final boolean possibleRing=tonalPersistence>=6;
                spectrum=bins; addSpectrogramFrame(bins); waveformSamples=wave; clippedSamples+=clippedNow; peakHz=detectedHz; low=l; mid=m; high=h;
                final double d=Math.max(-90,Math.min(0,dbfs)), f=peakHz, lo=low, mi=mid, hi=high;
                final long clipTotal=clippedSamples;
                if (!paused) runOnUiThread(() -> updateUi(d,f,lo,mi,hi,samplePeakDb,clipTotal,possibleRing));
            }
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("AUDIO INPUT STOPPED — RESTART ANALYSIS"));
            } finally { running=false; }
        },"StarkAudioAnalyzer");
        worker.start();
    }

    private String soundDoctorAdvice(double d,double l,double m,double h,long clipTotal){
        if(clipTotal>0) return "CHECK GAIN: digital near-full-scale samples detected. Reduce input gain and recheck.";
        if(d < -48) return "INPUT VERY LOW: check mic connection, channel mute, fader and input gain.";
        if(d > -12) return "LEVEL HOT: signal is close to digital peak. Lower gain slightly and recheck.";
        double total=l+m+h+1e-9;
        double lowRatio=l/total, midRatio=m/total, highRatio=h/total;
        if(lowRatio>0.55) return "BASS-HEAVY: check proximity effect, low-frequency rumble and high-pass filtering.";
        if(highRatio>0.50) return "BRIGHT / HARSH: inspect treble, sibilance and noisy sources before changing EQ.";
        if(midRatio>0.58) return "MIDRANGE-DOMINANT: check vocal/instrument balance and listen for boxiness.";
        return "NO OBVIOUS IMBALANCE: keep listening and compare with the actual room sound.";
    }

    private String eqCoachAdvice(double hz){
        if(hz<=0) return "WAITING FOR A CLEAR FREQUENCY PEAK.";
        if(hz<80) return String.format(java.util.Locale.US,"%.0f Hz • SUB-BASS: listen for rumble, handling noise or excessive low-end energy. Check mic stand and high-pass filter only if needed.",hz);
        if(hz<250) return String.format(java.util.Locale.US,"%.0f Hz • BASS: listen for boominess or proximity effect. Compare vocal clarity before reducing low frequencies.",hz);
        if(hz<500) return String.format(java.util.Locale.US,"%.0f Hz • LOW-MIDS: listen for a muddy or boxy sound. Check stage wash and nearby sources before making a narrow cut.",hz);
        if(hz<2000) return String.format(java.util.Locale.US,"%.0f Hz • MIDRANGE: important for speech and vocal body. Avoid large cuts; check intelligibility in the room.",hz);
        if(hz<5000) return String.format(java.util.Locale.US,"%.0f Hz • PRESENCE: affects speech clarity and attack. Listen for harshness or feedback before adjusting.",hz);
        return String.format(java.util.Locale.US,"%.0f Hz • TREBLE: listen for hiss, sibilance or excessive brightness. Check the source and mic placement first.",hz);
    }

    private void updateUi(double d,double hz,double l,double m,double h,double samplePeakDb,long clipTotal,boolean possibleRing){
        if (meterSamples == 0) { averageDb=d; meterSamples=1; }
        else { meterSamples++; averageDb += (d-averageDb)/Math.min(meterSamples,120); }
        maxDb=Math.max(maxDb,samplePeakDb);
        peakHoldDb=Math.max(samplePeakDb,peakHoldDb-0.08);
        if(stats!=null)stats.setText(String.format("AVG %.1f   PEAK %.1f dBFS",averageDb,maxDb));
        if(meter!=null){meter.setLevel(d,peakHoldDb);meter.invalidate();}
        peak.setText(String.format("PEAK FREQUENCY   %.0f Hz",hz));
        level.setText(String.format("INPUT LEVEL   %.1f dBFS",d));
        bands.setText(String.format("LOW %.2f    MID %.2f    HIGH %.2f",l,m,h));
        if(soundDoctor!=null) soundDoctor.setText(soundDoctorAdvice(d,l,m,h,clipTotal));
        if(eqCoach!=null) eqCoach.setText(eqCoachAdvice(hz));
        warning.setText(possibleRing?"POSSIBLE NARROWBAND RING: LISTEN / CHECK MIC & SPEAKER POSITION":"TONAL RING DETECTOR: NO PERSISTENT NARROW PEAK");
        warning.setTextColor(possibleRing?Color.rgb(255,170,90):Color.rgb(120,225,170));
        visualizer.invalidate();
        if(spectrogramView!=null)spectrogramView.invalidate();
        if(waveformView!=null)waveformView.invalidate();
        if(clipStatus!=null){clipStatus.setText("DIGITAL CLIPPING: "+clipTotal+" SAMPLES");clipStatus.setTextColor(clipTotal>0?Color.rgb(255,150,90):Color.rgb(120,225,170));}
    }

    private void stopAnalysis(){
        running=false;
        AudioRecord old=recorder; recorder=null;
        if(old!=null){try{old.stop();}catch(Exception ignored){} }
        Thread oldWorker=worker; worker=null;
        if(oldWorker!=null && oldWorker!=Thread.currentThread()){
            try{oldWorker.join(700);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        }
        if(old!=null){try{old.release();}catch(Exception ignored){}}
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
            float top=34, bottom=getHeight()-35, barW=Math.min(76,getWidth()*0.42f);
            float center=getWidth()*0.52f, barLeft=center-barW/2, barRight=center+barW/2;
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
            p.setColor(Color.rgb(12,18,22)); c.drawRect(barLeft,top,barRight,bottom,p);
            p.setShader(new android.graphics.LinearGradient(0,top,0,bottom,
                new int[]{Color.rgb(255,100,100),Color.rgb(255,225,120),Color.rgb(48,220,197)},
                new float[]{0f,0.38f,0.72f},android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(barLeft,levelY,barRight,bottom,p); p.setShader(null);
            p.setColor(Color.WHITE); p.setTextSize(14);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(12); c.drawText(channelLabel, center, 19, p);
            p.setTextSize(11);
            c.drawText(String.format(java.util.Locale.US,"%.1f",current), center, getHeight()-10, p);
        }
    }

    class SignalView extends View {
        private final Paint p=new Paint(3);
        SignalView(Context c){super(c);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c); c.drawColor(Color.rgb(12,18,24));
            float midY=getHeight()/2f;
            p.setColor(0x553FC9B0); p.setStrokeWidth(1);
            c.drawLine(0,midY,getWidth(),midY,p);
            c.drawLine(0,midY-getHeight()*0.35f,getWidth(),midY-getHeight()*0.35f,p);
            c.drawLine(0,midY+getHeight()*0.35f,getWidth(),midY+getHeight()*0.35f,p);
            float[] samples=waveformSamples; p.setColor(Color.rgb(80,230,190)); p.setStrokeWidth(2f);
            for(int i=1;i<samples.length;i++){
                float x1=(i-1)*getWidth()/(float)(samples.length-1),x2=i*getWidth()/(float)(samples.length-1);
                float y1=midY-samples[i-1]*getHeight()*0.42f,y2=midY-samples[i]*getHeight()*0.42f;
                c.drawLine(x1,y1,x2,y2,p);
            }
            p.setColor(Color.LTGRAY);p.setTextSize(10);c.drawText("LIVE PCM WAVEFORM",8,14,p);
        }
    }

    private synchronized void addSpectrogramFrame(float[] frame){
        System.arraycopy(frame,0,spectrogramHistory[spectrogramWriteIndex],0,31);
        spectrogramWriteIndex=(spectrogramWriteIndex+1)%spectrogramHistory.length;
    }

    class SpectrogramView extends View{
        private final Paint paint=new Paint(3);
        SpectrogramView(Context c){super(c);}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            canvas.drawColor(Color.rgb(9,12,25));
            float cellW=getWidth()/(float)spectrogramHistory.length;
            float cellH=getHeight()/31f;
            synchronized(MainActivity.this){
                for(int x=0;x<spectrogramHistory.length;x++){
                    int frame=(spectrogramWriteIndex+x)%spectrogramHistory.length;
                    for(int band=0;band<31;band++){
                        float v=spectrogramHistory[frame][band];
                        int red=(int)(35+Math.min(1,v)*190);
                        int green=(int)(25+Math.min(1,v)*95);
                        int blue=(int)(75+Math.min(1,v)*170);
                        paint.setColor(Color.rgb(Math.min(255,red),Math.min(255,green),Math.min(255,blue)));
                        float top=getHeight()-(band+1)*cellH;
                        canvas.drawRect(x*cellW,top,(x+1)*cellW+1,top+cellH+1,paint);
                    }
                }
            }
            paint.setColor(Color.WHITE);paint.setTextSize(11);
            canvas.drawText("RECENT AUDIO ENERGY  •  LIVE",8,14,paint);
        }
    }

    class AnalyzerView extends View{
        Paint p=new Paint(3); AnalyzerView(Context c){super(c);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.rgb(15,11,30));
            float[] a=spectrum;float gap=6,bw=(getWidth()-gap*(a.length+1))/a.length;
            p.setColor(Color.rgb(169,112,255));
            for(int i=0;i<a.length;i++){float h=a[i]*(getHeight()-48),x=gap+i*(bw+gap);
                c.drawRoundRect(new RectF(x,getHeight()-h-10,x+bw,getHeight()-10),5,5,p);}
            p.setColor(Color.rgb(175,145,220));p.setTextSize(12);c.drawText("31-BAND RTA  •  LIVE",10,18,p);
        }
    }
}
