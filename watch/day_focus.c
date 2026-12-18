#include <zephyr/kernel.h>
#include <zephyr/bluetooth/gatt.h>
#include <zephyr/sys/printk.h>
#include <zephyr/sys/byteorder.h>
#include "focus.h"
#include "day_focus.h"

#define DAY_UUID(id) BT_UUID_DECLARE_128(BT_UUID_128_ENCODE(id, 0x42ac, 0x43bd, 0x966c, 0x1601ab2470be))
static struct focus_clock timer;
static struct k_spinlock guard;

static ssize_t receive_focus(struct bt_conn *conn, const struct bt_gatt_attr *attr,
                             const void *buf, uint16_t len, uint16_t offset, uint8_t flags)
{
    if (offset) return BT_GATT_ERR(BT_ATT_ERR_INVALID_OFFSET);
    if (len != 1) return BT_GATT_ERR(BT_ATT_ERR_INVALID_ATTRIBUTE_LEN);
    k_spinlock_key_t key = k_spin_lock(&guard);
    int result = focus_set(&timer, *(const uint8_t *)buf, k_uptime_get());
    k_spin_unlock(&guard, key);
    return result ? BT_GATT_ERR(BT_ATT_ERR_VALUE_NOT_ALLOWED) : 1;
}

/* A read is a snapshot. It must not consume a pending wake-up message. */
static ssize_t read_focus(struct bt_conn *conn, const struct bt_gatt_attr *attr,
                          void *buf, uint16_t len, uint16_t offset)
{
    k_spinlock_key_t key = k_spin_lock(&guard);
    uint16_t seconds = focus_remaining(&timer, k_uptime_get());
    k_spin_unlock(&guard, key);
    uint8_t data[2];
    sys_put_le16(seconds, data);
    return bt_gatt_attr_read(conn, attr, buf, len, offset, data, sizeof(data));
}

BT_GATT_SERVICE_DEFINE(day_focus,
    BT_GATT_PRIMARY_SERVICE(DAY_UUID(0x7217a001)),
    BT_GATT_CHARACTERISTIC(DAY_UUID(0x7217a002), BT_GATT_CHRC_READ | BT_GATT_CHRC_WRITE,
                           BT_GATT_PERM_READ_ENCRYPT | BT_GATT_PERM_WRITE_ENCRYPT,
                           read_focus, receive_focus, NULL)
);

extern void hpi_disp_show_toast(const char *message, uint32_t duration_ms);
static unsigned face_seconds;

void day_focus_format(char *date, size_t length)
{
    if (face_seconds) {
        snprintk(date, length, "FOCUS %02u:%02u", face_seconds / 60, face_seconds % 60);
    }
}

/* Called only from the active LVGL thread. Never draw from Bluetooth callbacks. */
void day_focus_display(bool active, bool may_notify)
{
    if (!active) {
        face_seconds = 0; /* Keep the original date in always-on mode. */
        return;
    }
    k_spinlock_key_t key = k_spin_lock(&guard);
    int64_t now = k_uptime_get();
    face_seconds = focus_remaining(&timer, now);
    int event = may_notify ? focus_poll(&timer, now) : QUIET;
    k_spin_unlock(&guard, key);
    if (event == QUIET) return;
    if (event == FINISHED) hpi_disp_show_toast("Focus done", 6000);
    else if (event == STOPPED) hpi_disp_show_toast("Focus cancelled", 2500);
    else {
        static char msg[32];
        snprintk(msg, sizeof(msg), "Focus %02u:%02u", face_seconds / 60, face_seconds % 60);
        hpi_disp_show_toast(msg, 2500);
    }
}
