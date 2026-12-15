#include "../Neuron.h"
#include <iostream>
#include <limits>
#include <vector>
#include <utility>

using yvora::Neuron;
using Sample = std::pair<Neuron::Input, int>;
void require(bool condition, const char* message) {
    if (!condition) throw std::runtime_error(message);
}
double meanLoss(const Neuron& n, const std::vector<Sample>& data) {
    double total = 0;
    for (const auto& s : data) total += n.loss(s.first, s.second);
    return total / data.size();
}
int main() {
    Neuron n;
    const std::vector<Sample> train = {
        {{.9,.95,.85,.9},1}, {{.8,.9,.7,.8},1}, {{.7,.95,.8,.75},1},
        {{.9,.05,.85,.9},0}, {{.1,.5,.1,.8},0}, {{.5,.2,.4,.7},0},
        {{.15,.9,.1,.9},0}, {{.85,.1,.8,.8},0}
    };
    const std::vector<Sample> test = {
        {{.82,.92,.79,.85},1}, {{.76,.98,.75,.8},1},
        {{.88,.08,.8,.9},0}, {{.12,.8,.13,.8},0}, {{.4,.25,.35,.75},0},
        {{.91,.12,.85,.85},0}
    };
    require(n.predict(train[0].first) == .5, "zero initialization");
    Neuron one;
    one.train({1,0,0,0}, 1, .1);
    require(std::abs(one.weights()[0] - .05) < 1e-12 &&
            std::abs(one.bias() - .05) < 1e-12, "gradient update");
    require(Neuron::sigmoid(1000) == 1 && Neuron::sigmoid(-1000) == 0, "stable sigmoid");
    const double before = meanLoss(n, train);
    for (int epoch = 0; epoch < 1000; ++epoch)
        for (const auto& s : train) n.train(s.first, s.second);
    const double after = meanLoss(n, train);
    require(after < before * .2, "training loss did not decrease enough");
    int correct = 0;
    for (const auto& s : test) {
        const double p = n.predict(s.first);
        correct += (p >= .5) == (s.second == 1);
    }
    require(correct == static_cast<int>(test.size()), "synthetic holdout classification");
    const auto weights = n.weights();
    const double bias = n.bias();
    int rejected = 0;
    try { n.train({0,0,0,std::numeric_limits<double>::quiet_NaN()}, 1); }
    catch (const std::invalid_argument&) { ++rejected; }
    try { n.train({0,0,0,0}, 2); }
    catch (const std::invalid_argument&) { ++rejected; }
    try { n.train({0,0,0,0}, 1, 0); }
    catch (const std::invalid_argument&) { ++rejected; }
    require(rejected == 3 && n.weights() == weights && n.bias() == bias, "invalid input handling");
    std::cout << "Training BCE: " << before << " -> " << after << '\n'
              << "Synthetic holdout: " << correct << '/' << test.size() << '\n'
              << "All tests passed\n";
}
