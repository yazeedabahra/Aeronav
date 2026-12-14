#include "../Network.h"
#include <sstream>
#include <numeric>
#include <limits>
using yvora::Network;
void check(bool ok,const char* msg){if(!ok) throw std::runtime_error(msg);}
int main(){
    Network n(8,3,42);
    // Three-class nonlinear XOR-like benchmark, not real gesture data.
    const std::array<Network::Input,4> x{{{0,0,.5,.5},{0,1,.5,.5},{1,0,.5,.5},{1,1,.5,.5}}};
    const int y[]={0,1,2,0};
    auto mean=[&](){double sum=0;for(int i=0;i<4;++i) sum+=n.loss(x[i],y[i]);return sum/4;};
    const double before=mean(); std::mt19937 rng(19); std::array<int,4> order{0,1,2,3};
    for(int e=0;e<1500;++e){std::shuffle(order.begin(),order.end(),rng);for(int i:order)n.train(x[i],y[i],.1);}
    const double after=mean(); check(after<.05 && after<before*.1,"nonlinear learning failed");
    const std::array<Network::Input,4> hold{{{.1,.1,.5,.5},{.1,.9,.5,.5},{.9,.1,.5,.5},{.9,.9,.5,.5}}};
    int correct=0;for(int i=0;i<4;++i){auto p=n.predict(hold[i]);check(std::abs(std::accumulate(p.begin(),p.end(),0.0)-1)<1e-12,"softmax sum");correct+=std::distance(p.begin(),std::max_element(p.begin(),p.end()))==y[i];}
    check(correct==4,"perturbed holdout failed");
    std::stringstream model;n.save(model);auto restored=Network::load(model);check(restored.predict(hold[0])==n.predict(hold[0]),"model roundtrip");
    auto old=n.predict(x[0]);int rejected=0;
    try{n.train(x[0],3);}catch(const std::invalid_argument&){++rejected;}
    try{n.train({0,0,0,std::numeric_limits<double>::quiet_NaN()},0);}catch(const std::invalid_argument&){++rejected;}
    try{n.train(x[0],0,0);}catch(const std::invalid_argument&){++rejected;}
    try{std::stringstream bad("YVORA_MLP_V1 999 3");Network::load(bad);}catch(const std::exception&){++rejected;}
    check(rejected==4 && n.predict(x[0])==old,"invalid input/model handling");
    std::cout<<"Parameters: "<<n.parameters()<<"; loss: "<<before<<" -> "<<after<<"; synthetic holdout: "<<correct<<"/4\n";
}
