#include "Neuron.h"
#include <algorithm>
#include <filesystem>
#include <fstream>
#include <iomanip>
#include <iostream>
#include <locale>
#include <random>
#include <set>
#include <sstream>
#include <vector>

using yvora::Neuron;
struct Sample { Neuron::Input x; int label; };
using Data = std::vector<Sample>;
constexpr auto Header = "speed,right_alignment,displacement,openness,label";
constexpr auto Version = "YVORA_NEURON_V1";

void require(bool ok, const char* message) { if (!ok) throw std::runtime_error(message); }
std::string trimCR(std::string s) { if (!s.empty() && s.back() == '\r') s.pop_back(); return s; }
double number(const std::string& s) {
    std::istringstream in(s); in.imbue(std::locale::classic());
    double v; require(bool(in >> v) && std::isfinite(v), "Invalid numeric field");
    in >> std::ws; require(in.eof(), "Unexpected numeric suffix"); return v;
}
void validate(const Neuron::Input& x) {
    for (double v : x) require(std::isfinite(v) && v >= 0 && v <= 1, "Feature outside [0,1]");
}
Data readCsv(const char* path, int minimumPerClass) {
    std::ifstream in(path); std::string line;
    require(bool(std::getline(in,line)) && trimCR(line) == Header, "Invalid CSV header or missing file");
    Data data; std::set<Neuron::Input> seen; int counts[2]{};
    while (std::getline(in,line)) {
        line=trimCR(line); if(line.empty()) continue;
        require(line.size() <= 512 && data.size() < 500, "CSV exceeds limits");
        std::istringstream row(line); Sample s{}; std::string field;
        for (double& v : s.x) { require(bool(std::getline(row,field,',')), "Missing feature"); v=number(field); }
        validate(s.x);
        require(bool(std::getline(row,field)) && (field=="0" || field=="1"), "Invalid binary label or extra field");
        s.label=field=="1";
        require(seen.insert(s.x).second, "Duplicate feature vector in CSV");
        ++counts[s.label]; data.push_back(s);
    }
    require(!in.bad(), "CSV read failed");
    require(counts[0]>=minimumPerClass && counts[1]>=minimumPerClass, "Insufficient examples per class");
    return data;
}
struct Model {
    Neuron::Input weights{}; double bias=0;
    double predict(const Neuron::Input& x) const {
        validate(x); double z=bias;
        for (std::size_t i=0;i<x.size();++i) z+=x[i]*weights[i];
        require(std::isfinite(z), "Model overflow"); return Neuron::sigmoid(z);
    }
};
Model load(const char* path) {
    std::ifstream in(path); in.imbue(std::locale::classic()); std::string version;
    require(bool(in >> version) && version==Version, "Invalid model version");
    Model m;
    for (double& w:m.weights) require(bool(in>>w) && std::isfinite(w) && std::abs(w)<=100000, "Invalid weight");
    require(bool(in>>m.bias) && std::isfinite(m.bias) && std::abs(m.bias)<=100000, "Invalid bias");
    in >> std::ws; require(in.eof(), "Unexpected model data"); return m;
}
void save(const char* path,const Model& m) {
    namespace fs=std::filesystem;
    const fs::path target(path), temp=target.string()+".tmp";
    require(!fs::exists(target) && !fs::exists(temp), "Choose a new model path");
    try {
        std::ofstream out(temp); out.imbue(std::locale::classic());
        out << Version << '\n' << std::setprecision(17);
        for(double w:m.weights) out<<w<<' ';
        out<<m.bias<<'\n'; out.close(); require(bool(out), "Model write failed");
        const Model check=load(temp.string().c_str());
        require(check.weights==m.weights && check.bias==m.bias, "Model round-trip failed");
        fs::rename(temp,target);
    } catch (...) { std::error_code ec; fs::remove(temp,ec); throw; }
}
void report(const Model& m,const Data& test) {
    int tp=0,tn=0,fp=0,fn=0;
    for(const auto& s:test) {
        const bool p=m.predict(s.x)>=.5;
        if(s.label) { if(p) ++tp; else ++fn; } else { if(p) ++fp; else ++tn; }
    }
    std::cout<<"test_samples="<<test.size()<<" TP="<<tp<<" TN="<<tn<<" FP="<<fp<<" FN="<<fn<<'\n'
        <<"accuracy="<<double(tp+tn)/test.size()<<" precision="<<(tp+fp?double(tp)/(tp+fp):0.0)
        <<" recall="<<double(tp)/(tp+fn)<<" false_positive_rate="<<double(fp)/(fp+tn)<<'\n';
}
int main(int argc,char** argv) {
    try {
        if(argc==5 && std::string(argv[1])=="train") {
            auto train=readCsv(argv[2],10); const auto test=readCsv(argv[3],5);
            std::set<Neuron::Input> seen; for(const auto& s:train) seen.insert(s.x);
            for(const auto& s:test) require(!seen.count(s.x), "Train/test feature overlap");
            Neuron n; auto loss=[&](){double total=0; for(const auto& s:train) total+=n.loss(s.x,s.label); return total/train.size();};
            const double before=loss(); std::mt19937 rng(42);
            for(int epoch=0;epoch<500;++epoch) {
                std::shuffle(train.begin(),train.end(),rng);
                for(const auto& s:train) n.train(s.x,s.label,.1);
            }
            const Model m{n.weights(),n.bias()};
            std::cout<<"train_samples="<<train.size()<<" BCE="<<before<<" -> "<<loss()<<'\n';
            report(m,test); save(argv[4],m);
            std::cout<<"Saved experimental model (not approved for action dispatch)\n";
        } else if(argc==7 && std::string(argv[1])=="predict") {
            Neuron::Input x{}; for(std::size_t i=0;i<x.size();++i) x[i]=number(argv[i+3]);
            std::cout<<std::setprecision(17)<<load(argv[2]).predict(x)<<'\n';
        } else { throw std::runtime_error("Usage: neuron_trainer train train.csv test.csv model.txt | predict model.txt speed right_alignment displacement openness"); }
        return 0;
    } catch(const std::exception& e) { std::cerr<<e.what()<<'\n'; return 1; }
}
