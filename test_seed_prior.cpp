#include "lkrl_host.h"
#include <cassert>
#include <cmath>
#include <iostream>
int main(){
 std::array<double,6> seed{1,0,2,0,1,3},warp{1,0,0,0,1,0};
 double a[6][6]{},b[6]{}; a[2][2]=a[5][5]=10;
 lkrl::LkApplySeedPrior(a,b,32,32,0,warp,seed,.031);
 for(double v:b)assert(v==0);assert(a[2][2]==10&&a[5][5]==10);
 a[2][2]=100; a[5][5]=0;
 lkrl::LkApplySeedPrior(a,b,32,32,0,warp,seed,0);for(double v:b)assert(v==0);
 lkrl::LkApplySeedPrior(a,b,32,32,0,warp,seed,.031);
 assert(b[2]>0&&b[5]>0&&a[2][2]>100&&a[5][5]>0);
 for(auto &row:a)for(double v:row)assert(std::isfinite(v));
 std::cout<<"PASS actual donor coherence-gated seed prior (isotropic, zero strength, anisotropic parent pull)\n";
}
