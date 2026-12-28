// Schreibt Antworten mit derselben Laufzeit, demselben Vokabelweg und denselben Einstellungen wie tools/npcmodel/npcmodel.cpp im Spiel.
// Aufruf: host <modell> <temperatur> <kerne> <entwürfe>. Eingabe je Frage: Zahl der Stücke, Startwert, Stücke mit Längen. Danach dieselbe Frage ohne Inhalt (Zahl 0, wenn es keine gibt).
// Ausgabe je Frage: Zahl der Entwürfe, dann je Entwurf zwei Bewertungen (mit und ohne Frage, je Wortteil) und der Text mit Länge.
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <iostream>
#include <string>
#include <vector>
#include "llama.h"
static llama_context * ctx; static const llama_vocab * vocab; static int nv;
static std::vector<llama_token> lies(int n) { std::vector<llama_token> t; for (int i = 0; i < n; i++) { size_t len; std::cin >> len; std::cin.get(); std::string s(len, 0); std::cin.read(&s[0], len); std::vector<llama_token> x(len + 8); int k = llama_tokenize(vocab, s.data(), (int) len, x.data(), (int) x.size(), i == 0, i % 2 == 0); t.insert(t.end(), x.begin(), x.begin() + k); } return t; }
static bool rechne(std::vector<llama_token> & t, int ab, bool alle) { for (int at = ab; at < (int) t.size();) { int n = std::min<int>(256, t.size() - at); llama_batch b = llama_batch_init(n, 0, 1); b.n_tokens = n; for (int i = 0; i < n; i++) { b.token[i] = t[at + i]; b.pos[i] = at + i; b.n_seq_id[i] = 1; b.seq_id[i][0] = 0; b.logits[i] = alle || at + i == (int) t.size() - 1; } int r = llama_decode(ctx, b); llama_batch_free(b); if (r) return false; at += n; } return true; }
static double lp(const float * l, llama_token k) { double m = l[0]; for (int i = 1; i < nv; i++) m = std::max<double>(m, l[i]); double s = 0; for (int i = 0; i < nv; i++) s += std::exp(l[i] - m); return l[k] - m - std::log(s); }
/** Mittlere Wahrscheinlichkeit der Antwort nach einem Vorspann, der schon gerechnet ist. [erste] ist die Bewertung des ersten Wortteils. */
static double wert(std::vector<llama_token> vor, const std::vector<llama_token> & a, const std::vector<float> & start) { llama_memory_seq_rm(llama_get_memory(ctx), 0, (int) vor.size(), -1); double s = lp(start.data(), a[0]); int n = (int) vor.size(); vor.insert(vor.end(), a.begin(), a.end() - 1); if (a.size() > 1) { rechne(vor, n, true); for (size_t i = 1; i < a.size(); i++) s += lp(llama_get_logits_ith(ctx, (int) i - 1), a[i]); } return s / a.size(); }
int main(int argc, char ** argv) {
    llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr); llama_backend_init(); const float temp = argc > 2 ? atof(argv[2]) : 0.5f; const int threads = argc > 3 ? atoi(argv[3]) : 2, viele = argc > 4 ? atoi(argv[4]) : 1;
    auto mp = llama_model_default_params(); auto * model = llama_model_load_from_file(argv[1], mp); if (!model) { fprintf(stderr, "Modell laesst sich nicht laden\n"); return 2; }
    auto cp = llama_context_default_params(); cp.n_ctx = 1024; cp.n_batch = cp.n_ubatch = 256; cp.n_threads = cp.n_threads_batch = threads; ctx = llama_init_from_model(model, cp); vocab = llama_model_get_vocab(model); nv = llama_vocab_n_tokens(vocab);
    int n; int64_t read = 0, wrote = 0, tr = 0, tw = 0, tb = 0;
    while (std::cin >> n) { unsigned seed; std::cin >> seed; auto t = lies(n); int m; std::cin >> m; auto leer = lies(m);
        llama_memory_clear(llama_get_memory(ctx), true); int64_t a = llama_time_us(); rechne(t, 0, false); int64_t b = llama_time_us(); read += t.size(); tr += b - a; std::vector<float> start(llama_get_logits_ith(ctx, -1), llama_get_logits_ith(ctx, -1) + nv);
        std::vector<std::vector<llama_token>> alle; std::vector<std::string> texte;
        for (int e = 0; e < viele; e++) { std::vector<llama_token> aus; std::string out; const bool gierig = temp <= 0; auto * c = llama_sampler_chain_init(llama_sampler_chain_default_params());
            llama_sampler_chain_add(c, llama_sampler_init_penalties(nv, 64, 1.1f, 0, 0));
            if (gierig) llama_sampler_chain_add(c, llama_sampler_init_greedy()); else { llama_sampler_chain_add(c, llama_sampler_init_top_k(40)); llama_sampler_chain_add(c, llama_sampler_init_top_p(0.9f, 1)); llama_sampler_chain_add(c, llama_sampler_init_temp(temp)); llama_sampler_chain_add(c, llama_sampler_init_dist(seed + e * 7919)); }
            if (e) { llama_memory_seq_rm(llama_get_memory(ctx), 0, (int) t.size() - 1, -1); std::vector<llama_token> rest = t; rechne(rest, (int) t.size() - 1, false); }
            for (int i = 0; i < 60; i++) { auto k = llama_sampler_sample(c, ctx, -1); if (llama_vocab_is_eog(vocab, k)) { aus.push_back(k); break; } char p[256]; int q = llama_token_to_piece(vocab, k, p, 256, 0, false); if (q > 0) out.append(p, q); aus.push_back(k); wrote++; std::vector<llama_token> g = t; g.insert(g.end(), aus.begin(), aus.end()); if (!rechne(g, (int) g.size() - 1, false)) break; }
            llama_sampler_free(c); if (std::find(texte.begin(), texte.end(), out) == texte.end() && !aus.empty()) { alle.push_back(aus); texte.push_back(out); } }
        int64_t d = llama_time_us(); tw += d - b; std::vector<double> mit(alle.size(), 0), ohne(alle.size(), 0);
        if (viele > 1) { for (size_t i = 0; i < alle.size(); i++) mit[i] = wert(t, alle[i], start);
            if (m) { llama_memory_clear(llama_get_memory(ctx), true); rechne(leer, 0, false); std::vector<float> s2(llama_get_logits_ith(ctx, -1), llama_get_logits_ith(ctx, -1) + nv); for (size_t i = 0; i < alle.size(); i++) ohne[i] = wert(leer, alle[i], s2); } }
        tb += llama_time_us() - d; std::cout << alle.size() << "\n"; for (size_t i = 0; i < alle.size(); i++) std::cout << mit[i] << " " << ohne[i] << " " << texte[i].size() << "\n" << texte[i] << "\n"; std::cout << std::flush; }
    fprintf(stderr, "gelesen %lld in %.1f s, geschrieben %lld in %.1f s, bewertet in %.1f s\n", (long long) read, tr / 1e6, (long long) wrote, tw / 1e6, tb / 1e6);
}
