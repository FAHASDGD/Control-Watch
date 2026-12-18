package dev.controlwatch.day;

import static dev.controlwatch.day.Main.*;
import static org.junit.Assert.*;
import android.bluetooth.*;
import android.os.Looper;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowBluetoothGatt;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35}, manifest=Config.NONE, shadows=MainTest.FakeGatt.class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class MainTest {
    @Implements(BluetoothGatt.class)
    public static class FakeGatt extends ShadowBluetoothGatt {
        final Map<UUID,BluetoothGattService> services = new HashMap<>();
        BluetoothGattCharacteristic pending;
        BluetoothGattDescriptor descriptor;

        @Implementation protected BluetoothGattService getService(UUID id) { return services.get(id); }
        @Implementation protected boolean readCharacteristic(BluetoothGattCharacteristic c) {
            assertNull(pending);
            assertNull(descriptor);
            pending=c;
            return true;
        }
        @Implementation protected boolean writeCharacteristic(BluetoothGattCharacteristic c) {
            return readCharacteristic(c);
        }
        @Implementation protected boolean setCharacteristicNotification(BluetoothGattCharacteristic c,boolean enabled) {
            return true;
        }
        @Implementation protected boolean writeDescriptor(BluetoothGattDescriptor d) {
            assertNull(pending);
            assertNull(descriptor);
            descriptor=d;
            return true;
        }
        void add(UUID service,UUID id,int properties) {
            BluetoothGattService s=new BluetoothGattService(service,0);
            BluetoothGattCharacteristic c=new BluetoothGattCharacteristic(id,properties,0);
            c.addDescriptor(new BluetoothGattDescriptor(standard("2902"),17));
            s.addCharacteristic(c);
            services.put(service,s);
        }
    }

    Main main;
    FakeGatt gatt;
    @Before public void setup() {
        main=Robolectric.buildActivity(Main.class).setup().get();
        assertFalse(main.start.isEnabled());
        main.link=ShadowBluetoothGatt.newInstance(
                BluetoothAdapter.getDefaultAdapter().getRemoteDevice("01:02:03:04:05:06"));
        gatt=Shadow.extract(main.link);
    }
    void answer(byte... data) {
        BluetoothGattCharacteristic c=gatt.pending;
        gatt.pending=null;
        c.setValue(data);
        main.callback.onCharacteristicRead(main.link,c,0);
    }
    void subscribed(String id,int mode) {
        BluetoothGattDescriptor d=gatt.descriptor;
        gatt.descriptor=null;
        assertEquals(standard(id),d.getCharacteristic().getUuid());
        assertEquals(mode,d.getValue()[0]);
        main.callback.onDescriptorWrite(main.link,d,0);
    }
    @Test public void stockWatchLeavesFocusOff() {
        gatt.add(standard("1809"),standard("2a1c"),32);
        main.configure();
        subscribed("2a1c",2);
        assertFalse(main.start.isEnabled());
        assertFalse(main.busy);
    }
    @Test public void reconnectReadSubscribeSendAndExpire() {
        gatt.add(standard("180a"),standard("2a26"),2);
        gatt.add(standard("180f"),standard("2a19"),18);
        gatt.add(standard("180d"),standard("2a37"),16);
        gatt.add(standard("1822"),standard("2a5e"),16);
        gatt.add(standard("1809"),standard("2a6e"),32);
        gatt.add(custom(1),custom(2),10);
        main.configure();
        answer("3.1.0+0".getBytes());
        answer((byte)73);
        answer((byte)60,(byte)0);
        subscribed("2a37",1);
        subscribed("2a19",1);
        subscribed("2a5e",1);
        subscribed("2a6e",2);
        assertTrue(main.start.isEnabled());
        assertTrue(main.battery.getText().toString().contains("73%"));
        assertTrue(main.revision.getText().toString().contains("3.1.0"));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(main.timer.getText().toString().contains("00:59"));
        main.value(standard("2a37"),new byte[]{6,75});
        main.value(standard("2a6e"),new byte[]{0,52,13,0,-2});
        main.value(standard("2a5e"),new byte[]{0,98,0,75,0});
        assertEquals("75  bpm",main.pulse.getText().toString());
        assertTrue(main.skin.getText().toString().contains("33.80"));
        assertTrue(main.oxygen.getText().toString().contains("98%"));
        main.start.performClick();
        assertArrayEquals(new byte[]{25},gatt.pending.getValue());
        assertFalse(main.start.isEnabled());
        gatt.pending=null;
        main.callback.onCharacteristicWrite(main.link,main.focus,0);
        answer((byte)220,(byte)5);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(66));
        assertEquals("—  bpm",main.pulse.getText().toString());
        assertFalse(main.skin.getText().toString().contains("33.80"));
        assertTrue(main.timer.getText().toString().contains("23:54"));
        main.close("done");
        assertFalse(main.cancel.isEnabled());
        assertFalse(main.oxygen.getText().toString().contains("98%"));
    }

    @Test public void cancelReadsBackZeroAndStopsTicking() {
        gatt.add(custom(1),custom(2),10);
        main.configure();
        answer((byte)90,(byte)0);
        assertTrue(main.timer.getText().toString().contains("01:30"));
        main.cancel.performClick();
        assertArrayEquals(new byte[]{0},gatt.pending.getValue());
        gatt.pending=null;
        main.callback.onCharacteristicWrite(main.link,main.focus,0);
        answer((byte)0,(byte)0);
        assertFalse(main.timer.getText().toString().contains("剩余"));
        assertTrue(main.start.isEnabled());
    }

    @Test public void timeoutIgnoresLateCallbacks() {
        gatt.add(custom(1),custom(2),10);
        BluetoothGatt old=main.link;
        main.configure();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(46));
        assertNull(main.link);
        main.callback.onCharacteristicRead(old,gatt.pending,0);
        assertFalse(main.cancel.isEnabled());
        assertTrue(main.state.getText().toString().contains("超时"));
    }
}
