#pragma once
#include <stdint.h>

struct focus_clock {
    int64_t deadline;
    int pending;
};

enum { FINISHED = -2, STOPPED = -1, QUIET = 0 };

static inline int focus_set(struct focus_clock *clock, unsigned minutes, int64_t now)
{
    if (minutes > 60) return -1;
    clock->deadline = minutes ? now + 60000LL * minutes : 0;
    clock->pending = minutes ? (int)minutes : STOPPED;
    return 0;
}

static inline int focus_poll(struct focus_clock *clock, int64_t now)
{
    int event = clock->pending;
    clock->pending = QUIET;
    if (clock->deadline && now >= clock->deadline) {
        clock->deadline = 0;
        return FINISHED;
    }
    return event;
}

/* Round up: a session with a fraction of a second left is still running. */
static inline uint16_t focus_remaining(const struct focus_clock *clock, int64_t now)
{
    if (clock->deadline <= now) return 0;
    return (uint16_t)((clock->deadline - now + 999) / 1000);
}
