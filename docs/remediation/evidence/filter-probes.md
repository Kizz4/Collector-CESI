# Sondes du filtre de coordonnées et des photos

Jouées le 01/01/2027 sur le code livré, dans un conteneur sans réseau :

```bash
bash tests/security-probes/run.sh
```

Crochets vides : le filtre n'a rien vu, la forme **passe**. 3 formes sur 19 sont arrêtées. Le caractère invisible de « camille​@mail.fr » est un espace de largeur nulle.

```text
== ScreeningProbe
Texte piégé le plus lent : 0.3 ms (20 motifs)
Domaine de milliers de points : pas de débordement de pile

camille@mail.fr                  [EMAIL_FOUND]
0612345678                       [PHONE_FOUND]
+33 6 12 34 56 78                [PHONE_FOUND]
camille @ mail.fr                []
camille(at)mail.fr               []
camille arobase mail point fr    []
camille＠mail.fr                  []
camille​@mail.fr                 []
0612 345 678                     []
06/12/34/56/78                   []
06_12_34_56_78                   []
O6 12 34 56 78                   []
06⏎12⏎34⏎56⏎78                   []
06 - - 12 34 56 78               []
０６１２３４５６７８                       []
zéro six douze trente-quatre     []
insta : camille_vintage          []
www.camille.fr                   []
t.me/camille                     []
== PhotoProbe
 10858  jpeg acceptée
  4142  jpeg refusée, NOT_AN_IMAGE
  1682  png acceptée
   131  png refusée, IMAGE_TOO_LARGE
 13187  png refusée, NOT_AN_IMAGE
Image la plus lente : 37.0 ms
```

Les photos : 30 000 fichiers abîmés au hasard, aucun plantage.
