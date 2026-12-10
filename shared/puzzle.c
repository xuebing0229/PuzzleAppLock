#include "puzzle.h"
#include <stdlib.h>

static int take(int32_t *pool, int remaining, int offset, int32_t *out) {
    if (offset < 0 || offset >= remaining) return 0;
    *out = pool[offset];
    pool[offset] = pool[remaining - 1];
    return 1;
}

int puzzle_draw(int group_count, const int32_t *portraits, int item_count,
                const int32_t *items, const int32_t *offsets, int32_t *out) {
    if (group_count < 1 || group_count > 10000 || item_count < 2 ||
        item_count > 100000 || !portraits || !items || !offsets || !out) return 0;
    int group = offsets[0], ratio = offsets[1];
    if (group < 0 || group >= group_count || ratio < 0 || ratio > 1) return 0;
    int replacements = item_count == 2 ? 2 : 3 - ratio;
    int32_t positions[9];
    for (int i=0; i<9; i++) {
        out[i] = portraits[group*9+i];
        positions[i] = i;
    }
    int32_t *item_pool = malloc((size_t)item_count * sizeof(*item_pool));
    if (!item_pool) return 0;
    for (int i=0; i<item_count; i++) item_pool[i] = items[i];
    for (int i=0; i<replacements; i++) {
        int32_t pos, item;
        if (!take(positions, 9-i, offsets[2+i], &pos) ||
            !take(item_pool, item_count-i, offsets[5+i], &item)) {
            free(item_pool);
            return 0;
        }
        out[pos] = item;
    }
    free(item_pool);
    return 1;
}
/* Only portraits (category 0) are correct. Items (1) and legacy decoys (2) are not. */
int puzzle_answer(const int32_t *categories, const int32_t *indices) {
    int mask=0;
    for(int i=0;i<PUZZLE_SIZE;i++) if(categories[indices[i]]==0) mask|=1<<i;
    return mask;
}
int puzzle_matches(int answer,int selection){return answer==selection;}
int puzzle_edge(int length,int edge){return (int)((int64_t)length*edge/3);}
