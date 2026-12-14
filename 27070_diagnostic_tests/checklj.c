#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include "tiny_dng_ljpeg92_v2.h"
int main(int argc,char**argv){if(argc!=3)return 2;FILE*f=fopen(argv[1],"rb");if(!f)return 3;fseek(f,0,SEEK_END);int n=ftell(f);rewind(f);uint8_t*b=malloc(n);if(fread(b,1,n,f)!=n)return 4;fclose(f);int w,h,bits,c;tdng_lj92 l;int r=tdng_lj92_open(&l,b,n,&w,&h,&bits,&c);if(r||bits!=16||c!=1){fprintf(stderr,"open %d bits %d c %d\n",r,bits,c);return 5;}uint16_t*out=malloc(w*h*2);r=tdng_lj92_decode(l,out,w,0,NULL,0);if(r){fprintf(stderr,"decode %d\n",r);return 6;}f=fopen(argv[2],"wb");fwrite(out,2,w*h,f);fclose(f);tdng_lj92_close(l);free(b);free(out);return 0;}
