#pragma once
#include <stdint.h>
#ifdef _WIN32
#define API __declspec(dllexport)
#else
#define API __attribute__((visibility("default")))
#endif
#define PUZZLE_SIZE 9
/* Draw nine distinct indices. Each random offset is in [0, remaining). */
API int puzzle_draw(int count, const int32_t *offsets, int32_t *out);
API int puzzle_answer(const int32_t *categories, const int32_t *indices);
API int puzzle_matches(int answer, int selection);
API int puzzle_edge(int length, int edge);
