package dev.controlwatch.day;

import android.app.Activity;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

@SuppressWarnings("deprecation") // GATT methods available on Android 8 through Android 15
public class Main extends Activity {
    static final int INK=0xff0d141c, CARD=0xff192431, WHITE=0xfff4f7fa,
            MINT=0xff83ebcc, MUTED=0xffb2c5d8, GOLD=0xffffce90;
    final Handler ui = new Handler(Looper.getMainLooper());
    final Set<String> seen = new HashSet<>();
    final ArrayDeque<BluetoothGattCharacteristic> reads = new ArrayDeque<>();
    final ArrayDeque<BluetoothGattCharacteristic> streams = new ArrayDeque<>();
    final Set<UUID> subscribed = new HashSet<>();
    LinearLayout devices;
    TextView state, pulse, battery, timer, skin, oxygen, revision, info;
    Button start, cancel, disconnect;
    SeekBar minutes;
    BluetoothGatt link;
    BluetoothGattCharacteristic focus;
    ScanCallback scan;
    BluetoothLeScanner scanner;
    boolean busy, focusReadFailed;
    long end;
    int requested;

    static UUID standard(String id) {
        return UUID.fromString("0000"+id+"-0000-1000-8000-00805f9b34fb");
    }
    static UUID custom(int id) {
        return UUID.fromString("7217a00"+id+"-42ac-43bd-966c-1601ab2470be");
    }

    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    GradientDrawable surface(int color,int radius) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }
    LinearLayout box(LinearLayout parent, boolean horizontal) {
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
        layout.topMargin=dp(10);
        if (!horizontal) {
            box.setBackground(surface(CARD,20));
            box.setPadding(dp(18),dp(12),dp(18),dp(16));
        }
        parent.addView(box,layout);
        return box;
    }
    TextView line(LinearLayout box,String s,int size,int color) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(0,dp(4),0,dp(4));
        if (size>=19) t.setTypeface(Typeface.DEFAULT_BOLD);
        if (box.getOrientation()==LinearLayout.HORIZONTAL)
            box.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        else box.addView(t);
        return t;
    }
    Button button(LinearLayout box,String label,boolean primary,View.OnClickListener action) {
        Button b=new Button(this);
        b.setText(label); b.setOnClickListener(action);
        b.setBackground(surface(primary?MINT:0xff29394c,14));
        b.setTextColor(primary?INK:WHITE); b.setAllCaps(false);
        b.setMinHeight(dp(48)); b.setTextSize(15);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        if(box.getOrientation()==LinearLayout.HORIZONTAL) {
            params.width=0; params.weight=primary?2:1;
            if(box.getChildCount()>0)params.setMarginStart(dp(10));
        } else params.topMargin=dp(8);
        box.addView(b,params);
        return b;
    }
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView view=new ScrollView(this);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(INK);
        page.setPadding(dp(18),dp(42),dp(18),dp(52));
        view.addView(page); setContentView(view);
        line(page,"HEALTHYPI   /   MOVE",12,MINT).setLetterSpacing(.16f);
        line(page,"腕间日常",28,WHITE);
        state=line(page,"打开手表蓝牙，搜索并选择自己的设备",14,MUTED);
        LinearLayout actions=box(page,true);
        button(actions,"搜索手表",true,v->search());
        disconnect=button(actions,"断开",false,v->{stopScan(); close("已断开");});
        devices=new LinearLayout(this); devices.setOrientation(LinearLayout.VERTICAL);
        page.addView(devices);

        LinearLayout health=box(page,false);
        LinearLayout top=box(health,true);
        line(top,"实时心率",15,MUTED);
        battery=line(top,"",14,MINT); battery.setGravity(Gravity.END);
        pulse=line(health,"",38,WHITE);
        skin=line(health,"",16,WHITE);
        oxygen=line(health,"",16,WHITE);
        revision=line(health,"",13,MUTED);

        LinearLayout card=box(page,false);
        line(card,"专注时间",20,WHITE);
        timer=line(card,"",17,GOLD);
        minutes=new SeekBar(this); minutes.setMax(59);
        minutes.setProgress(getPreferences(0).getInt("duration",25)-1);
        minutes.setProgressTintList(ColorStateList.valueOf(GOLD));
        minutes.setThumbTintList(ColorStateList.valueOf(GOLD));
        minutes.setContentDescription("专注时长，1 到 60 分钟");
        card.addView(minutes,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout controls=box(card,true);
        start=button(controls,"发送到手表",true,v->send(minutes.getProgress()+1));
        cancel=button(controls,"取消",false,v->send(0));
        info=line(card,"",14,MUTED);
        line(page,"数据仅在本机显示，供日常参考。血氧请在手表上发起点测。",13,MUTED);
        minutes.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int progress,boolean user){ tick.run(); }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        clearValues();
    }
    final Runnable tick=new Runnable() {
        public void run() {
            ui.removeCallbacks(this);
            long remaining=end-SystemClock.elapsedRealtime();
            long left=(remaining+999)/1000;
            String text="设定 "+(minutes.getProgress()+1)+" 分钟"+(left>0?
                    String.format(Locale.ROOT,"    ·    剩余 %02d:%02d",left/60,left%60):"");
            if(!text.contentEquals(timer.getText()))timer.setText(text);
            // No idle polling. Align the next redraw with the watch snapshot.
            if(remaining>0)ui.postDelayed(this,1+(remaining-1)%1000);
        }
    };
    void enabled(Button b,boolean value) {
        b.setEnabled(value); b.setAlpha(value?1f:.42f);
    }
    void countdown(int seconds) {
        end=SystemClock.elapsedRealtime()+seconds*1000L;
        tick.run();
    }
    void enable(boolean ready) {
        busy=!ready;
        enabled(start,ready && focus!=null);
        enabled(cancel,start.isEnabled());
        enabled(disconnect,link!=null || scan!=null || !seen.isEmpty());
        ui.removeCallbacks(expire);
        if(busy && link!=null)ui.postDelayed(expire,45000);
    }
    String[] permissions() {
        return Build.VERSION.SDK_INT>=31 ? new String[]{"android.permission.BLUETOOTH_SCAN",
            "android.permission.BLUETOOTH_CONNECT"} : new String[]{"android.permission.ACCESS_FINE_LOCATION"};
    }
    public void onRequestPermissionsResult(int code,String[] p,int[] results) {
        super.onRequestPermissionsResult(code,p,results);
        for(String s:permissions()) if(checkSelfPermission(s)!=PackageManager.PERMISSION_GRANTED) {
            state.setText("请允许附近设备或旧版 Android 定位权限"); return;
        }
        search();
    }
    void stopScan() {
        ScanCallback old=scan; scan=null;
        if(old!=null) try {scanner.stopScan(old);} catch(IllegalStateException | SecurityException ignored){}
        devices.removeAllViews(); seen.clear();
    }
    void search() {
        for(String s:permissions()) if(checkSelfPermission(s)!=0) {
            requestPermissions(permissions(),1); return;
        }
        stopScan(); close("搜索中…");
        BluetoothAdapter a=getSystemService(BluetoothManager.class).getAdapter();
        if(a==null || (scanner=a.getBluetoothLeScanner())==null) {
            state.setText("请打开手机蓝牙"); return;
        }
        ScanCallback cb=new ScanCallback() {
            public void onScanResult(int type,ScanResult result) {
                if(scan!=this) return;
                BluetoothDevice d=result.getDevice();
                String name=result.getScanRecord()==null?null:result.getScanRecord().getDeviceName();
                if(name==null) name=d.getName();
                if(name==null || !name.toLowerCase(Locale.ROOT).contains("healthypi")
                   || !seen.add(d.getAddress())) return;
                button(devices,name+"  "+d.getAddress(),false,v->connect(d));
            }
            public void onScanFailed(int error) {
                if(scan==this){ stopScan(); close("扫描失败 "+error); }
            }
        };
        scan=cb; enabled(disconnect,true);
        try {scanner.startScan(cb);} catch(IllegalStateException | SecurityException e) {
            stopScan(); close("请检查蓝牙和权限"); return;
        }
        ui.postDelayed(()->{
            if(scan!=cb)return;
            scan=null;
            try {scanner.stopScan(cb);} catch(IllegalStateException | SecurityException ignored){}
            enabled(disconnect,!seen.isEmpty());
            state.setText(seen.isEmpty()?"未发现手表，请检查广播和权限":"点击设备连接");
        },12000);
    }
    final Runnable stalePulse=()->pulse.setText("—  bpm");
    final Runnable staleSkin=()->skin.setText("皮温    —");
    final Runnable expire=()->{if(link!=null && busy)close("操作超时，请重新连接");};
    void clearValues() {
        reads.clear(); streams.clear(); subscribed.clear();
        focus=null; focusReadFailed=false; countdown(0);
        enable(false);
        ui.removeCallbacks(stalePulse); ui.removeCallbacks(staleSkin);
        stalePulse.run(); staleSkin.run();
        battery.setText("电量  —"); oxygen.setText("血氧    —");
        revision.setText("固件版本  —"); info.setText("需连接安装了专注扩展的手表");
    }
    void close(String msg) {
        BluetoothGatt g=link; link=null;
        if(g!=null)try {g.close();} catch(SecurityException ignored){}
        clearValues(); state.setText(msg);
    }
    void connect(BluetoothDevice d) {
        stopScan(); close("正在连接，请核对手表配对码…");
        link=d.connectGatt(this,false,callback,BluetoothDevice.TRANSPORT_LE,
                BluetoothDevice.PHY_LE_1M_MASK,ui);
        if(link==null)close("连接失败，请检查蓝牙");
        else enable(false);
    }
    BluetoothGattCharacteristic find(UUID service,UUID id) {
        BluetoothGattService s=link.getService(service);
        return s==null?null:s.getCharacteristic(id);
    }
    BluetoothGattCharacteristic find(String service,String id) {
        return find(standard(service),standard(id));
    }
    void readLater(BluetoothGattCharacteristic c) {
        if(c!=null && (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ)!=0)
            reads.add(c);
    }
    void listenLater(BluetoothGattCharacteristic c) {
        if(c!=null)streams.add(c);
    }
    void configure() {
        state.setText("读取手表数据，请按系统提示配对…");
        focus=find(custom(1),custom(2));
        readLater(find("180a","2a26"));
        BluetoothGattCharacteristic bas=find("180f","2a19");
        readLater(bas);
        readLater(focus);
        listenLater(find("180d","2a37"));
        listenLater(bas);
        listenLater(find("1822","2a5e"));
        // The 3.1.0 source uses BT_UUID_TEMPERATURE_VAL rather than the documented 2A1C.
        BluetoothGattCharacteristic temp=find("1809","2a6e");
        listenLater(temp!=null ? temp : find("1809","2a1c"));
        nextOperation();
    }
    // Start at most one ATT transaction. Its callback advances the queue.
    void nextOperation() {
        enable(false);
        while(!reads.isEmpty()) {
            BluetoothGattCharacteristic c=reads.remove();
            if(link.readCharacteristic(c))return;
            if(c==focus)focusReadFailed=true;
        }
        while(!streams.isEmpty()) {
            BluetoothGattCharacteristic c=streams.remove();
            BluetoothGattDescriptor desc=c.getDescriptor(standard("2902"));
            int flags=c.getProperties();
            boolean indicate=(flags & BluetoothGattCharacteristic.PROPERTY_INDICATE)!=0;
            if(!indicate && (flags & BluetoothGattCharacteristic.PROPERTY_NOTIFY)==0)continue;
            if(desc==null || !link.setCharacteristicNotification(c,true))continue;
            desc.setValue(indicate ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                                   : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            if(link.writeDescriptor(desc))return;
            link.setCharacteristicNotification(c,false);
        }
        enable(true);
        if(!subscribed.contains(standard("2a37")))pulse.setText("心率不可用");
        if(!subscribed.contains(standard("2a5e")))oxygen.setText("血氧    未订阅");
        else if(oxygen.getText().toString().endsWith("—"))oxygen.setText("血氧    等待点测");
        if(!subscribed.contains(standard("2a6e")) && !subscribed.contains(standard("2a1c")))
            skin.setText("皮温    未订阅");
        state.setText("已连接   ·   "+subscribed.size()+" 项数据订阅成功");
        if(focus==null)info.setText("未检测到专注扩展，仍可查看手表数据");
        else if(focusReadFailed)info.setText("进度读取失败，请检查配对后重连");
        else if((focus.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ)==0)
            info.setText("旧版扩展仅支持发送，无法读回进度");
        else info.setText("已同步手表计时。再次发送会替换当前计时。");
    }
    void send(int n) {
        if(busy || focus==null)return;
        requested=n;
        focus.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
        focus.setValue(new byte[]{(byte)n});
        if(link.writeCharacteristic(focus)) {
            enable(false);
            info.setText("等待手表确认，请按系统提示配对");
        } else info.setText("未能发送，请重新连接");
    }
    void value(UUID id,byte[] v) {
        if(v==null)return;
        if(standard("2a26").equals(id)) {
            String version=new String(v,StandardCharsets.UTF_8).trim();
            if(!version.isEmpty())revision.setText("固件版本  "+version);
        } else if(standard("2a19").equals(id)) {
            if(v.length==1 && (v[0]&255)<=100)battery.setText("电量  "+(v[0]&255)+"%");
        } else if(standard("2a37").equals(id)) {
            int bpm=MoveData.pulse(v);
            pulse.setText(bpm>0?bpm+"  bpm":"—  bpm");
            ui.removeCallbacks(stalePulse); ui.postDelayed(stalePulse,15000);
        } else if(standard("2a5e").equals(id)) {
            double percent=MoveData.oxygen(v);
            if(!Double.isNaN(percent)) {
                String received=android.text.format.DateFormat.getTimeFormat(this).format(new Date());
                oxygen.setText(String.format(Locale.ROOT,"血氧    %.0f%%   ·   %s 收到",percent,received));
            }
        } else if(standard("2a6e").equals(id) || standard("2a1c").equals(id)) {
            double celsius=MoveData.skinCelsius(v);
            if(!Double.isNaN(celsius)) {
                skin.setText(String.format(Locale.ROOT,"皮温    %.2f °C",celsius));
                ui.removeCallbacks(staleSkin); ui.postDelayed(staleSkin,65000);
            }
        }
    }
    void readResult(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data,int status) {
        if(g!=link)return;
        if(c.getUuid().equals(custom(2))) {
            int seconds=status==0?MoveData.seconds(data):-1;
            focusReadFailed=seconds<0;
            if(!focusReadFailed)countdown(seconds);
        } else if(status==0)value(c.getUuid(),data);
        nextOperation();
    }
    // connectGatt dispatches these callbacks on ui. Ignore callbacks from older sessions.
    final BluetoothGattCallback callback=new BluetoothGattCallback(){
        public void onConnectionStateChange(BluetoothGatt g,int status,int next){
            if(g!=link)return;
            if(status!=0 || next==BluetoothProfile.STATE_DISCONNECTED)close("连接已断开 "+status);
            else if(next==BluetoothProfile.STATE_CONNECTED && !g.discoverServices())close("无法发现服务");
        }
        public void onServicesDiscovered(BluetoothGatt g,int status){
            if(g!=link)return;
            if(status!=0){close("服务发现失败");return;}
            configure();
        }
        public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
            readResult(g,c,c.getValue(),status);
        }
        public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v,int status){
            readResult(g,c,v,status);
        }
        public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){
            if(g!=link)return;
            if(status==0)subscribed.add(d.getCharacteristic().getUuid());
            else g.setCharacteristicNotification(d.getCharacteristic(),false);
            nextOperation();
        }
        public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
            if(g==link)value(c.getUuid(),c.getValue());
        }
        public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v){
            if(g==link)value(c.getUuid(),v);
        }
        public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
            if(g!=link || !custom(2).equals(c.getUuid()))return;
            if(status!=0){
                enable(true); info.setText("写入失败 "+status+"，检查配对后重试");return;
            }
            countdown(requested*60);
            if(requested>0)getPreferences(0).edit().putInt("duration",requested).apply();
            readLater(focus);
            nextOperation();
            if(!focusReadFailed)info.setText(requested==0?"已取消计时":"手表已接受计时，断开后仍可继续");
        }
    };
    protected void onDestroy(){
        stopScan(); close(""); ui.removeCallbacksAndMessages(null); super.onDestroy();
    }
}
