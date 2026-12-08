# CryptoFlow Performance Benchmark Report

## Executive summary

Recursive Dynamic Multiplication reduced repeated fixed-circulant matrix-vector evaluation time by 38.07–79.18% (1.61–4.80x) relative to the current naive Java implementation across five tested dimensions. The largest observed speedup was 4.80x at N=256. Preparation is more expensive, so fixed-matrix reuse is the intended workload. Full experimental AES-128 decryption showed a 4.50% time reduction; encryption showed a 0.72% reduction with overlapping JMH confidence intervals. These are implementation- and workload-specific results, not general AES acceleration or production security claims.

## Environment and reproducibility

| Component | Value |
|---|---|
| CPU | AMD Ryzen 7 8700G, 8 cores / 16 logical processors |
| Physical memory reported by OS | 50,644,660,224 bytes (47.17 GiB) |
| OS | Windows 11 Pro, 10.0.26300, build 26300 |
| JDK | Eclipse Temurin 21.0.13.1+2-LTS |
| JMH | 1.37 |
| JVM arguments | None explicitly supplied |
| Mode | AverageTime (ns/op) |
| Threads / forks | 1 / 2 |
| Warm-up | 3 iterations x 1 second per fork |
| Measurement | 5 iterations x 1 second per fork |
| GC profiler | Enabled |
| Source baseline | `20a51e4aa5dc13e27226f41251ec25451bb91410` |
| Working tree at environment capture | Modified `pom.xml`; untracked `src/jmh/` and `benchmarks/` |

The benchmark source was not committed when the environment was recorded. The baseline hash alone does not identify the exact measured source. Record a subsequent source commit and verify that it matches the measured code; rerun from that commit if exact reproducibility is required.

Raw results: [matrix-results.json](results/matrix-results.json), [aes-results.json](results/aes-results.json). All 30 matrix and 6 AES configurations contain two forks of five measurement iterations (360 primary measurement observations; observations within a fork need not be independent).

## Methodology

Matrix benchmarks use circulant matrices of dimensions 4, 16, 64, 256 and 512 over GF(2^8). For each size, both strategies use the same deterministic seed (`42 + size`), one fixed coefficient vector and a cyclic pool of 256 pre-generated input vectors. Preparation is performed once per trial for repeated evaluation. The vector selection cost is included in evaluation and end-to-end benchmarks. Random input generation is excluded. Preparation, evaluation and single-use end-to-end are separate JMH methods; the last prepares a new matrix before each multiply.

AES benchmarks measure one 16-byte block with fixed known-answer input and key, using already initialized experimental AES instances or JCA `AES/ECB/NoPadding`. Setup validates the known answer and excludes key expansion, matrix preparation and JCA initialization. ECB is used solely as a single-block reference. The JCA provider and hardware intrinsics were not independently verified.

## Matrix execution times

All values below are mean ± JMH-reported score error in ns/op. Speedup = Naive mean / Dynamic mean; >1 favors Dynamic. The reported error bounds are not confidence intervals for the speedup itself.

### Repeated evaluation (primary experiment)

| N | Naive (ns/op) | Dynamic (ns/op) | Naive / Dynamic |
|---:|---:|---:|---:|
| 4 | 137.748 ± 0.936 | 85.310 ± 0.975 | 1.615x |
| 16 | 2,374.215 ± 10.508 | 792.768 ± 6.645 | 2.995x |
| 64 | 23,255.583 ± 115.269 | 8,283.134 ± 70.131 | 2.808x |
| 256 | 361,659.237 ± 1,738.882 | 75,304.959 ± 674.937 | 4.803x |
| 512 | 1,330,016.768 ± 79,582.484 | 283,943.794 ± 1,971.040 | 4.684x |

### Preparation

| N | Naive (ns/op) | Dynamic (ns/op) | Naive / Dynamic |
|---:|---:|---:|---:|
| 4 | 20.643 ± 0.131 | 71.969 ± 0.730 | 0.287x |
| 16 | 25.779 ± 0.195 | 610.578 ± 9.048 | 0.042x |
| 64 | 46.725 ± 0.567 | 5,630.786 ± 61.052 | 0.008x |
| 256 | 224.206 ± 8.772 | 50,905.795 ± 330.889 | 0.004x |
| 512 | 520.032 ± 4.986 | 138,038.485 ± 1,154.623 | 0.004x |

### Single-use end-to-end

| N | Naive (ns/op) | Dynamic (ns/op) | Naive / Dynamic |
|---:|---:|---:|---:|
| 4 | 104.652 ± 0.861 | 160.334 ± 0.704 | 0.653x |
| 16 | 1,723.456 ± 4.161 | 1,478.912 ± 14.217 | 1.165x |
| 64 | 23,458.930 ± 4,018.645 | 14,069.974 ± 106.017 | 1.667x |
| 256 | 348,105.276 ± 1,063.426 | 126,288.549 ± 807.742 | 2.756x |
| 512 | 1,323,122.309 ± 45,129.159 | 425,318.777 ± 4,011.179 | 3.111x |

The evaluation confidence intervals do not overlap at any tested size. Speedup is not monotonic; the 512-size naive evaluation has a larger reported error. Single-use Dynamic is slower at N=4 but faster at the four larger sizes in this run. Separate measurements are not necessarily additive because of JIT compilation, inlining, escape analysis, allocation and workload context. In particular, at N=4 naive end-to-end (104.652 ns) is faster than standalone naive evaluation (137.748 ns); this should not be interpreted as negative preparation cost.

## Amortized preparation cost

For a fixed matrix used K times, model total time as `T(K) = P + K*E`, and average cost per vector as `P/K + E`. Model speedup is `(P_naive + K*E_naive)/(P_dynamic + K*E_dynamic)`. If E_naive > E_dynamic, the continuous crossover is `(P_dynamic - P_naive)/(E_naive - E_dynamic)`. Strictly faster integer K is `max(1, floor(crossover) + 1)`. These are estimates from separate benchmark means, not measured batch workloads.

| N | Continuous crossover K | Model speedup K=1 | K=10 | K=100 | K=1000 |
|---:|---:|---:|---:|---:|---:|
| 4 | 0.979 | 1.007x | 1.511x | 1.604x | 1.614x |
| 16 | 0.370 | 1.710x | 2.784x | 2.972x | 2.993x |
| 64 | 0.373 | 1.675x | 2.629x | 2.789x | 2.806x |
| 256 | 0.177 | 2.867x | 4.499x | 4.770x | 4.799x |
| 512 | 0.131 | 3.153x | 4.467x | 4.661x | 4.682x |

The mean-based model predicts a crossover below one operation for all five sizes. **Do not claim a measured one-operation break-even**: at N=4 the model predicts 1.007x at K=1 while the actual single-use measurement gives 0.653x. The discrepancy shows why directly measured batch reuse workloads are needed to validate a precise crossover. At large K the model approaches the measured repeated-evaluation ratio. No direct batch-size sweep was performed.

## Allocation per operation

Reported `gc.alloc.rate.norm` in B/op (rounded to two decimals). This is allocation traffic, not retained prepared-matrix memory or peak heap use.

| N | Preparation Naive | Preparation Dynamic | Evaluation Naive | Evaluation Dynamic | End-to-end Naive | End-to-end Dynamic |
|---:|---:|---:|---:|---:|---:|---:|
| 4 | 120.00 | 792.00 | 32.00 | 72.00 | 128.00 | 864.00 |
| 16 | 264.00 | 7,512.00 | 80.02 | 216.01 | 320.01 | 7,728.01 |
| 64 | 840.00 | 68,952.04 | 272.16 | 792.06 | 1,088.16 | 69,728.10 |
| 256 | 3,144.00 | 625,752.35 | 1,042.50 | 3,096.52 | 4,162.40 | 628,833.30 |
| 512 | 6,216.00 | 1,881,368.96 | 2,073.19 | 6,169.95 | 8,284.55 | 1,887,522.94 |

Repeated evaluation allocates a result array for Naive and a result plus a `2*N-2` integer scratch array for Dynamic. The measured differences are consistent with the current array allocation model. At N=512 Dynamic preparation allocates about 1.88 MB per invocation; reusing the prepared matrix avoids repeatedly incurring that traffic. This does not measure retained tree size.

## AES-128 single-block performance

| Operation | Strategy | Mean ± JMH error (ns/op) | Allocation (B/op) |
|---|---|---:|---:|
| encrypt | NAIVE | 3,253.741 ± 22.868 | 2,704.022 |
| encrypt | DYNAMIC | 3,230.380 ± 18.741 | 4,144.022 |
| encrypt | JCA | 11.004 ± 0.148 | 32.000 |
| decrypt | NAIVE | 3,402.355 ± 7.256 | 2,704.024 |
| decrypt | DYNAMIC | 3,249.095 ± 11.713 | 4,144.022 |
| decrypt | JCA | 10.979 ± 0.162 | 32.000 |

Dynamic encryption has a mean speedup of 1.007x (0.72% less time), with overlapping JMH intervals; there is no clear encryption improvement in this experiment. Dynamic decryption has a mean speedup of 1.047x (4.50% less time) with separated reported intervals. The difference in allocation is approximately 1,440 B/block, consistent with 9 rounds x 4 columns x 40 B of scratch allocation. JCA is about 293–310x faster than the experimental implementations for these specific measurements. Hardware acceleration is a possible explanation but was not verified.

## Reproduce

Run in a clean environment using the Maven wrapper. On Windows, use PowerShell:

```powershell
.\mvnw.cmd clean verify
.\mvnw.cmd -Pbenchmark clean verify
New-Item -ItemType Directory -Force -Path benchmarks/results
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*MatrixMultiplicationBenchmark.*" -wi 3 -i 5 -w 1s -r 1s -f 2 -t 1 -prof gc -foe true -rf json -rff benchmarks/results/matrix-results.json
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*Aes128Benchmark.*" -wi 3 -i 5 -w 1s -r 1s -f 2 -t 1 -prof gc -foe true -rf json -rff benchmarks/results/aes-results.json
```

## Limitations and future work

- One machine, one JVM version, single-threaded fixed-matrix workload and one deterministic coefficient vector per size; no claim of generalization across all matrices, hardware or providers.
- Two forks and five measurement iterations per fork; further independent runs can improve confidence.
- The vector pool is finite and may influence cache locality. AES uses fixed known-answer data, not a varying-block workload.
- The comparison is against the current naive Java baseline, not all optimized circulant multiplication algorithms.
- Allocation traffic does not quantify retained memory; no heap profiling or verified hardware-intrinsic analysis was performed.
- The amortization model is not a direct measurement of batch workloads. A batch reuse sweep could validate the crossover.
- Scratch-buffer reuse and specialized small-matrix operations are potential optimizations, not implemented or measured improvements.
- Experimental AES is research-only and not suitable for production cryptography. JCA AES-GCM is a separate feature, not benchmarked here.

## Conclusion

The strongest demonstrated result is repeated matrix-vector multiplication with a fixed circulant matrix and reusable preparation: up to 4.80x speedup relative to the current naive implementation. Preparation overhead and allocation trade-offs must be reported separately. The AES application demonstrates functional integration, not a comparable full-cipher speedup. This baseline is sufficient to document the current research integration before proceeding to backend engineering.
