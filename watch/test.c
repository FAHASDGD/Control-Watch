#include <assert.h>
#include "focus.h"
int main(void) {
    struct focus_clock t = {0};
    assert(focus_poll(&t,0)==QUIET);
    assert(!focus_set(&t,25,100));
    assert(focus_remaining(&t,100)==1500);
    assert(focus_remaining(&t,101)==1500);
    assert(focus_remaining(&t,1100)==1499);
    assert(focus_poll(&t,100)==25);
    assert(focus_set(&t,61,101)<0);
    assert(focus_poll(&t,1500099)==QUIET);
    assert(focus_remaining(&t,1500099)==1);
    assert(focus_remaining(&t,1500100)==0);
    assert(focus_poll(&t,1500100)==FINISHED);
    assert(focus_poll(&t,1500101)==QUIET);
    assert(!focus_set(&t,60,0));
    assert(focus_remaining(&t,0)==3600);
    assert(!focus_set(&t,5,1));
    assert(focus_remaining(&t,1)==300);
    assert(!focus_set(&t,0,2));
    assert(focus_remaining(&t,2)==0);
    assert(focus_poll(&t,2)==STOPPED);
    assert(focus_poll(&t,3600000)==QUIET);
    assert(!focus_set(&t,1,4000000000LL));
    assert(focus_poll(&t,4000060001LL)==FINISHED);
}
