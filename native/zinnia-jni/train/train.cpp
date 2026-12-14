// Trains a zinnia model from prepare.py's samples, and scores one.
//
//   train samples.tsv out.model WEIGHTS [THREADS]
//   train --score some.model test.tsv
//
// zinnia's own trainer goes through one character at a time and writes a text
// model for its converter to pack. This one fits the same thing, a linear
// classifier for each character against all the others, over zinnia's own
// features and on several cores, and writes the packed file itself. WEIGHTS is
// how many weights a character may keep; it sets the size of the file.
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <functional>
#include <iostream>
#include <map>
#include <random>
#include <sstream>
#include <string>
#include <thread>
#include <unordered_map>
#include <utility>
#include <vector>

#include "feature.h"
#include "zinnia.h"

namespace {

// zinnia/common.h, which the jni build does not install either.
const unsigned int kMagic = 0xef71821u;
const unsigned int kVersion = 1;

// What a wrong answer costs while fitting. The one character counts three
// times what each other does: it has a handful of samples against thousands.
const double kCost = 0.01;
const double kOwnCost = 0.03;
const int kRounds = 60;

// As zinnia keeps a weight in the file.
struct Weight {
  int index;
  float value;
};

struct Sample {
  int character;
  std::vector<Weight> features;
  double square;
};

// "x,y x,y;x,y x,y" into zinnia's strokes.
void readInk(const std::string &ink, zinnia::Character *out) {
  out->set_width(1000);
  out->set_height(1000);
  std::stringstream strokes(ink);
  std::string stroke;
  for (int i = 0; std::getline(strokes, stroke, ';'); ++i) {
    std::stringstream points(stroke);
    int x, y;
    char comma;
    while (points >> x >> comma >> y) out->add(i, x, y);
  }
}

int score(const char *model, const char *tests) {
  zinnia::Recognizer *recognizer = zinnia::Recognizer::create();
  if (!recognizer->open(model)) {
    std::cerr << recognizer->what() << "\n";
    return 1;
  }
  std::ifstream in(tests);
  std::string row;
  int total = 0, first = 0, four = 0, eight = 0;
  while (std::getline(in, row)) {
    const size_t tab = row.find('\t');
    zinnia::Character *ink = zinnia::Character::create();
    readInk(row.substr(tab + 1), ink);
    zinnia::Result *result = recognizer->classify(*ink, 8);
    for (size_t i = 0; result && i < result->size(); ++i) {
      if (row.compare(0, tab, result->value(i)) != 0) continue;
      first += i < 1;
      four += i < 4;
      ++eight;
      break;
    }
    ++total;
    delete result;
    delete ink;
  }
  printf("%d characters: first %.3f, in four %.3f, in eight %.3f\n", total, first * 1.0 / total, four * 1.0 / total,
         eight * 1.0 / total);
  delete recognizer;
  return 0;
}

}  // namespace

int main(int argc, char **argv) {
  if (argc == 4 && !strcmp(argv[1], "--score")) return score(argv[2], argv[3]);
  if (argc < 4) {
    std::cerr << "train samples.tsv out.model WEIGHTS [THREADS]\ntrain --score some.model test.tsv\n";
    return 1;
  }
  const size_t keep = atoi(argv[3]);
  const int threads = argc > 4 ? atoi(argv[4]) : 4;

  std::vector<Sample> samples;
  std::vector<std::string> names;
  std::map<std::string, int> characters;
  // zinnia numbers its features sparsely; these are the ones that occur.
  std::unordered_map<int, int> places;
  std::vector<int> indices;
  std::ifstream in(argv[1]);
  std::string row;
  while (std::getline(in, row)) {
    const size_t tab = row.find('\t');
    const std::string name = row.substr(0, tab);
    if (characters.emplace(name, names.size()).second) names.push_back(name);
    zinnia::Character *ink = zinnia::Character::create();
    readInk(row.substr(tab + 1), ink);
    zinnia::Features features;
    features.read(*ink);
    delete ink;
    Sample sample{characters[name], {}, 0.0};
    for (const zinnia::FeatureNode *f = features.get(); f->index >= 0; ++f) {
      const auto place = places.emplace(f->index, indices.size());
      if (place.second) indices.push_back(f->index);
      sample.features.push_back({place.first->second, f->value});
      sample.square += f->value * f->value;
    }
    samples.push_back(std::move(sample));
  }
  const size_t count = samples.size(), width = indices.size(), classes = names.size();
  std::vector<double> spread(width, 0.0);
  for (const Sample &s : samples)
    for (const Weight &f : s.features) spread[f.index] += f.value * f.value / count;
  fprintf(stderr, "%zu characters, %zu samples, %zu features\n", classes, count, width);

  std::vector<std::vector<Weight>> weights(classes);
  std::vector<float> biases(classes);
  std::atomic<size_t> next(0);
  const auto work = [&] {
    std::vector<double> w(width), alpha(count);
    std::vector<int> live;
    for (size_t c; (c = next++) < classes;) {
      std::mt19937 random(static_cast<unsigned int>(c) + 1);
      std::fill(w.begin(), w.end(), 0.0);
      std::fill(alpha.begin(), alpha.end(), 0.0);
      const auto everything = [&] {
        live.resize(count);
        for (size_t i = 0; i < count; ++i) live[i] = static_cast<int>(i);
      };
      everything();
      // Dual coordinate descent for a linear SVM with squared loss. Most
      // samples are nothing like this character and settle on the first
      // round, so a round leaves those out and the last one asks them all.
      for (int round = 0; round < kRounds && !live.empty(); ++round) {
        const bool all = live.size() == count;
        std::shuffle(live.begin(), live.end(), random);
        std::vector<int> unsettled;
        double worst = 0;
        for (const int i : live) {
          const Sample &s = samples[i];
          const bool own = s.character == static_cast<int>(c);
          const double y = own ? 1 : -1, slack = 0.5 / (own ? kOwnCost : kCost);
          double gradient = 0;
          for (const Weight &f : s.features) gradient += w[f.index] * f.value;
          gradient = y * gradient - 1 + slack * alpha[i];
          if (alpha[i] == 0 && gradient > 0.3 && round > 0) continue;
          unsettled.push_back(i);
          const double step = alpha[i] == 0 ? std::min(gradient, 0.0) : gradient;
          worst = std::max(worst, std::fabs(step));
          if (std::fabs(step) < 1e-12) continue;
          const double before = alpha[i];
          alpha[i] = std::max(before - gradient / (s.square + slack), 0.0);
          const double change = (alpha[i] - before) * y;
          for (const Weight &f : s.features) w[f.index] += change * f.value;
        }
        live.swap(unsettled);
        if (worst < 0.1) {
          if (all) break;
          everything();
        }
      }
      // Feature 0 is always 1: its weight is the bias, kept apart in the file.
      std::vector<std::pair<double, int>> order;
      for (size_t j = 0; j < width; ++j) {
        if (indices[j] == 0) {
          biases[c] = static_cast<float>(w[j]);
        } else if (std::fabs(w[j]) > 1e-4) {
          order.push_back({std::fabs(w[j]) * std::sqrt(spread[j]), static_cast<int>(j)});
        }
      }
      if (order.size() > keep) {
        std::nth_element(order.begin(), order.begin() + keep, order.end(), std::greater<std::pair<double, int>>());
        order.resize(keep);
      }
      for (const auto &o : order) weights[c].push_back({indices[o.second], static_cast<float>(w[o.second])});
      std::sort(weights[c].begin(), weights[c].end(), [](const Weight &a, const Weight &b) { return a.index < b.index; });
    }
  };
  std::vector<std::thread> pool;
  for (int t = 0; t < threads; ++t) pool.emplace_back(work);
  for (std::thread &t : pool) t.join();

  FILE *out = fopen(argv[2], "wb");
  if (!out) {
    std::cerr << "cannot write " << argv[2] << "\n";
    return 1;
  }
  const unsigned int header[3] = {0, kVersion, static_cast<unsigned int>(classes)};
  fwrite(header, sizeof(unsigned int), 3, out);
  // zinnia finds nothing by name, but its own converter writes them sorted.
  for (const auto &character : characters) {
    char name[16] = {0};
    strncpy(name, character.first.c_str(), sizeof(name) - 1);
    fwrite(name, 1, sizeof(name), out);
    fwrite(&biases[character.second], sizeof(float), 1, out);
    const std::vector<Weight> &own = weights[character.second];
    fwrite(own.data(), sizeof(Weight), own.size(), out);
    const Weight end = {-1, 0.0f};
    fwrite(&end, sizeof(Weight), 1, out);
  }
  const unsigned int size = static_cast<unsigned int>(ftell(out)), magic = size ^ kMagic;
  rewind(out);
  fwrite(&magic, sizeof(unsigned int), 1, out);
  fclose(out);
  printf("%s: %u bytes\n", argv[2], size);
  return 0;
}
