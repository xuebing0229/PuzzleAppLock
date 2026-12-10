#pragma once
#include <stdint.h>
#ifdef _WIN32
#define API __declspec(dllexport)
#else
#define API __attribute__((visibility("default")))
#endif
#define PUZZLE_SIZE 9
/* Portraits: group_count consecutive groups of nine indices in original row-major order; items: distinct indices.
 * Offsets: group, ratio, three replacement-position offsets, three item offsets.
 * Each offset is uniformly sampled by the platform within the corresponding bound. */
#define PUZZLE_OFFSETS 8
API int puzzle_draw(int group_count, const int32_t *portraits, int item_count, const int32_t *items, const int32_t *offsets, int32_t *out);
API int puzzle_answer(const int32_t *categories, const int32_t *indices);
API int puzzle_matches(int answer, int selection);
API int puzzle_edge(int length, int edge);
