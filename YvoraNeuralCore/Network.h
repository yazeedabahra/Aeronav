#pragma once
#include <array>
#include <vector>
#include <cmath>
#include <algorithm>
#include <random>
#include <stdexcept>
#include <iomanip>
#include <iostream>
#include <locale>

namespace yvora {
// Experimental dense MLP: four normalized features, one tanh hidden layer, softmax output.
class Network {
public:
    using Input = std::array<double,4>;
    Network(int hidden=8, int classes=3, unsigned seed=42): h_(hidden), c_(classes) {
        if(h_<2 || h_>32 || c_<2 || c_>8) throw std::invalid_argument("invalid network shape");
        w1_.resize(h_*4); b1_.resize(h_); w2_.resize(c_*h_); b2_.resize(c_);
        std::mt19937 rng(seed);
        auto init=[&](std::vector<double>& w, int fanIn, int fanOut){
            double limit=std::sqrt(6.0/(fanIn+fanOut));
            std::uniform_real_distribution<double> d(-limit,limit);
            for(double& v:w) v=d(rng);
        };
        init(w1_,4,h_); init(w2_,h_,c_);
    }
    int classes() const noexcept { return c_; }
    std::size_t parameters() const noexcept { return w1_.size()+b1_.size()+w2_.size()+b2_.size(); }
    std::vector<double> predict(const Input& x) const { return forward(x).p; }
    double loss(const Input& x,int label) const { checkLabel(label); auto f=forward(x); return f.logSum-f.z[label]; }
    // SGD; gradients for both layers are computed before any parameter changes.
    double train(const Input& x,int label,double rate=.05) {
        checkLabel(label);
        if(!std::isfinite(rate) || rate<=0 || rate>1) throw std::invalid_argument("invalid learning rate");
        auto f=forward(x); auto d=f.p; d[label]-=1;
        std::vector<double> dh(h_,0);
        for(int j=0;j<h_;++j) {
            for(int k=0;k<c_;++k) dh[j]+=w2_[k*h_+j]*d[k];
            dh[j]*=1-f.a[j]*f.a[j];
        }
        Network next=*this;
        for(int k=0;k<c_;++k) {
            next.b2_[k]-=rate*d[k];
            for(int j=0;j<h_;++j) next.w2_[k*h_+j]-=rate*d[k]*f.a[j];
        }
        for(int j=0;j<h_;++j) {
            next.b1_[j]-=rate*dh[j];
            for(int i=0;i<4;++i) next.w1_[j*4+i]-=rate*dh[j]*x[i];
        }
        next.validate(); *this=std::move(next); return f.logSum-f.z[label];
    }
    // Distinct schema from the binary neuron; output class meanings are defined below.
    void save(std::ostream& out) const {
        out.imbue(std::locale::classic());
        out<<"YVORA_MLP_V1 "<<h_<<' '<<c_<<'\n'<<std::setprecision(17);
        for(const auto* v:{&w1_,&b1_,&w2_,&b2_}) { for(double n:*v) out<<n<<' '; out<<'\n'; }
        if(!out) throw std::runtime_error("network write failed");
    }
    static Network load(std::istream& in) {
        in.imbue(std::locale::classic()); std::string tag; int h,c;
        if(!(in>>tag>>h>>c) || tag!="YVORA_MLP_V1") throw std::runtime_error("invalid network header");
        Network n(h,c);
        for(auto* v:{&n.w1_,&n.b1_,&n.w2_,&n.b2_}) for(double& x:*v)
            if(!(in>>x)) throw std::runtime_error("missing network parameter");
        in>>std::ws; if(!in.eof()) throw std::runtime_error("trailing network data");
        n.validate(); return n;
    }
private:
    struct Forward { std::vector<double> a,z,p; double logSum; };
    int h_,c_; std::vector<double> w1_,b1_,w2_,b2_;
    void checkLabel(int label) const { if(label<0 || label>=c_) throw std::invalid_argument("invalid class"); }
    void validate() const {
        for(const auto* v:{&w1_,&b1_,&w2_,&b2_}) for(double n:*v)
            if(!std::isfinite(n) || std::abs(n)>100000) throw std::runtime_error("invalid network parameter");
    }
    Forward forward(const Input& x) const {
        for(double v:x) if(!std::isfinite(v)||v<0||v>1) throw std::invalid_argument("feature outside [0,1]");
        Forward f{std::vector<double>(h_),std::vector<double>(c_),std::vector<double>(c_),0};
        for(int j=0;j<h_;++j){ double z=b1_[j]; for(int i=0;i<4;++i) z+=w1_[j*4+i]*x[i]; f.a[j]=std::tanh(z); }
        for(int k=0;k<c_;++k){ f.z[k]=b2_[k]; for(int j=0;j<h_;++j) f.z[k]+=w2_[k*h_+j]*f.a[j]; }
        double max=*std::max_element(f.z.begin(),f.z.end()), sum=0;
        for(int k=0;k<c_;++k){f.p[k]=std::exp(f.z[k]-max); sum+=f.p[k];}
        for(double& p:f.p) p/=sum;
        f.logSum=max+std::log(sum); return f;
    }
};
} // namespace yvora
