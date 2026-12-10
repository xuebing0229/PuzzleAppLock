#include "puzzle.h"
#include <stdlib.h>
int puzzle_draw(int count, const int32_t *offsets, int32_t *out) {
    if (count < PUZZLE_SIZE || count > 100000 || !offsets || !out) return 0;
    int32_t *pool = malloc((size_t)count * sizeof(*pool));
    if (!pool) return 0;
    for (int i=0;i<count;i++) pool[i]=i;
    for (int i=0;i<PUZZLE_SIZE;i++) {
        int n=count-i, j=offsets[i];
        if(j<0 || j>=n){free(pool);return 0;}
        out[i]=pool[j]; pool[j]=pool[n-1];
    }
    free(pool);return 1;
}
/* Categories: 0 portrait, 1 item, 2 decoy. */
int puzzle_answer(const int32_t *categories, const int32_t *indices) {
    int mask=0;
    for(int i=0;i<PUZZLE_SIZE;i++) if(categories[indices[i]]!=2) mask|=1<<i;
    return mask;
}
int puzzle_matches(int answer,int selection){return answer==selection;}
int puzzle_edge(int length,int edge){return (int)((int64_t)length*edge/3);}
