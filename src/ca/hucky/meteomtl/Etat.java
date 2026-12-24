package ca.hucky.meteomtl;

/** Tout ce que la scène doit savoir pour se dessiner. Java pur, sans Android. */
public final class Etat implements Cloneable {
    public static final class Heure { public String heure, temp, genre; public boolean nuit; public double val; }
    public static final class Jour { public String jour, max, min, genre, pop; }

    public String ville = "Montréal", temp, unite = "C", ciel = "", ligne = "", ligneCourte = "";
    /** clear, partly, cloud, fog, drizzle, rain, ice, snow, storm */
    public String genre = "clear";
    /** 0 faible, 1 normal, 2 fort */
    public int force = 1;
    public double celsius = 10, vent = 5, ressenti = 10;
    /** Neige au sol en mètres ; négatif si la source ne le dit pas. */
    public double neigeSol = -1;
    public boolean nuit, poudrerie;
    /** 0 au lever, 1 au coucher (du soleil le jour, de la lune la nuit). */
    public double arc = .5, lune = .5;
    public int jourAnnee = 180, derive = 0;
    /** 0..1 : choisit qui passe dans la rue ; change toutes les demi-heures. */
    public double graine = .3, heure = 12;
    /** Les 24 prochaines heures, une par une, en commençant par celle en cours. */
    public Heure[] heures = {};
    public Jour[] jours = {};

    public Etat copie() { try { return (Etat) clone(); } catch (CloneNotSupportedException e) { throw new RuntimeException(e); } }
}
