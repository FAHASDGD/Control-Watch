#pragma once
#include <stdbool.h>
#include <stddef.h>

/* Both functions are confined to the LVGL thread. */
void day_focus_display(bool active, bool may_notify);
void day_focus_format(char *date, size_t length);
