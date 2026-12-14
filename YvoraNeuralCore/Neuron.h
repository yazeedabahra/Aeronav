#pragma once
#include <array>
#include <cmath>
#include <stdexcept>

namespace yvora {
// Feature order: speed, rightward alignment, displacement, palm openness.
// Each input must be normalized to [0,1]. This is a binary classifier.
class Neuron {
public:
    using Input = std::array<double, 4>;
    static double sigmoid(double z) noexcept {
        if (z >= 0) return 1.0 / (1.0 + std::exp(-z));
        const double e = std::exp(z);
        return e / (1.0 + e);
    }
    double predict(const Input& x) const { return sigmoid(logit(x)); }
    double loss(const Input& x, int label) const {
        checkLabel(label);
        const double z = logit(x);
        return std::fmax(z, 0.0) - label*z + std::log1p(std::exp(-std::abs(z)));
    }
    // One supervised SGD step for sigmoid + binary cross-entropy.
    // Returns the loss before updating; no mutation on invalid input.
    double train(const Input& x, int label, double rate = 0.1) {
        checkLabel(label);
        if (!std::isfinite(rate) || rate <= 0 || rate > 1)
            throw std::invalid_argument("learning rate must be in (0,1]");
        const double before = loss(x, label);
        const double error = predict(x) - label;
        Input next = weights_;
        for (std::size_t i = 0; i < next.size(); ++i) {
            next[i] -= rate * error * x[i];
            if (!std::isfinite(next[i])) throw std::overflow_error("weight overflow");
        }
        const double nextBias = bias_ - rate * error;
        if (!std::isfinite(nextBias)) throw std::overflow_error("bias overflow");
        weights_ = next;
        bias_ = nextBias;
        return before;
    }
    const Input& weights() const noexcept { return weights_; }
    double bias() const noexcept { return bias_; }
private:
    Input weights_{};
    double bias_ = 0;
    static void checkLabel(int label) {
        if (label != 0 && label != 1) throw std::invalid_argument("binary label required");
    }
    double logit(const Input& x) const {
        double z = bias_;
        for (std::size_t i = 0; i < x.size(); ++i) {
            if (!std::isfinite(x[i]) || x[i] < 0 || x[i] > 1)
                throw std::invalid_argument("features must be finite and in [0,1]");
            z += weights_[i] * x[i];
        }
        if (!std::isfinite(z)) throw std::overflow_error("logit overflow");
        return z;
    }
};
} // namespace yvora
