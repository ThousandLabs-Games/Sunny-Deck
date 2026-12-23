#pragma once
#include <string>
#include <vector>
#include <stdint.h>
// Renvoie [fréquence, allumé, éteint, allumé...] en microsecondes, ou une liste vide si le code est invalide.
std::vector<int32_t> coder(const std::string &code);
// Fonctions reconnues par un modèle de climatiseur : "min,max|modes|vitesses|volets V|volets H|options"
std::string capacites(int protocole, int modele);
