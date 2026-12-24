package ca.hucky.meteomtl;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** La météo toutes les 30 minutes, quand il y a du réseau. Survit aux redémarrages. */
public class Tache extends JobService {
    static void programme(Context c) {
        JobScheduler j = c.getSystemService(JobScheduler.class); if (j.getPendingJob(1) != null) return;
        j.schedule(new JobInfo.Builder(1, new ComponentName(c, Tache.class)).setPeriodic(30 * Meteo.MIN).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }
    /** Le téléchargement a raté (souvent le Wi-Fi qui se réveille) : on réessaie dès qu'il y a du réseau. */
    static void bientot(Context c) {
        JobScheduler j = c.getSystemService(JobScheduler.class); if (j.getPendingJob(2) != null) return;
        j.schedule(new JobInfo.Builder(2, new ComponentName(c, Tache.class)).setMinimumLatency(5000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setBackoffCriteria(2 * Meteo.MIN, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
    }
    static void arrete(Context c) { JobScheduler j = c.getSystemService(JobScheduler.class); j.cancel(1); j.cancel(2); }
    @Override public boolean onStartJob(final JobParameters p) {
        final Context c = getApplicationContext();
        new Thread(new Runnable() { @Override public void run() { boolean ok = false; try { ok = WidgetMeteo.toutFaire(c, 12 * Meteo.MIN, p.getJobId() == 2 ? "nouvel essai" : "tâche de fond"); } finally { jobFinished(p, !ok); } } }).start(); return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }
}
