package com.voicetask.app.speech;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/**
 * Encapsule {@link SpeechRecognizer} : démarrage de l'écoute, résultats
 * partiels et traduction des erreurs en messages lisibles.
 */
public class SpeechManager implements RecognitionListener {

    /** Callbacks utilisés par les écrans. */
    public interface Listener {
        void onListeningStarted();

        void onPartialResult(String text);

        void onFinalResult(String text);

        void onSpeechError(String message);

        void onListeningEnded();
    }

    private final Context context;
    private final Listener listener;
    private SpeechRecognizer recognizer;
    private boolean listening;

    public SpeechManager(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    public static boolean isSpeechRecognitionAvailable(Context context) {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    /** Intent utilisé par le moteur système et par le repli via activité. */
    public static Intent createRecognizerIntent(Context context) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR");
        intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Dictez votre tâche…");
        if (context != null) {
            intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName());
        }
        return intent;
    }

    public boolean isListening() {
        return listening;
    }

    public void startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener.onSpeechError("La reconnaissance vocale n'est pas disponible sur cet appareil.");
            return;
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context);
            recognizer.setRecognitionListener(this);
        }
        if (listening) {
            recognizer.cancel();
        }
        try {
            recognizer.startListening(createRecognizerIntent(context));
            listening = true;
            listener.onListeningStarted();
        } catch (Exception exception) {
            listening = false;
            listener.onSpeechError("Impossible de démarrer le microphone.");
        }
    }

    public void stopListening() {
        if (recognizer != null && listening) {
            try {
                recognizer.stopListening();
            } catch (Exception ignored) {
                // rien à faire : le service peut déjà être arrêté
            }
        }
        listening = false;
    }

    public void destroy() {
        if (recognizer != null) {
            try {
                recognizer.destroy();
            } catch (Exception ignored) {
                // le service peut déjà être détruit
            }
            recognizer = null;
        }
        listening = false;
    }

    // ------------------------------------------------------- RecognitionListener

    @Override
    public void onReadyForSpeech(Bundle params) {
        // l'interface affiche déjà l'état d'écoute
    }

    @Override
    public void onBeginningOfSpeech() {
        // signal visuel déjà géré par onListeningStarted
    }

    @Override
    public void onRmsChanged(float rmsdB) {
        // niveau sonore non utilisé dans cette version
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
        // non utilisé
    }

    @Override
    public void onEndOfSpeech() {
        listening = false;
    }

    @Override
    public void onError(int error) {
        listening = false;
        listener.onSpeechError(errorMessage(error));
        listener.onListeningEnded();
    }

    @Override
    public void onResults(Bundle results) {
        listening = false;
        ArrayList<String> matches = results == null
                ? null
                : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) {
            listener.onSpeechError("Aucune parole n'a été détectée. Réessayez.");
        } else {
            listener.onFinalResult(matches.get(0));
        }
        listener.onListeningEnded();
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        ArrayList<String> matches = partialResults == null
                ? null
                : partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches != null && !matches.isEmpty()) {
            listener.onPartialResult(matches.get(0));
        }
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
        // non utilisé
    }

    private static String errorMessage(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Erreur audio. Réessayez.";
            case SpeechRecognizer.ERROR_CLIENT:
                return "Le service de reconnaissance s'est arrêté.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "L'accès au microphone est refusé.";
            case SpeechRecognizer.ERROR_NETWORK:
                return "Réseau indisponible pour la reconnaissance.";
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Délai réseau dépassé. Réessayez.";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "Je n'ai pas compris. Réessayez en parlant distinctement.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Le service de reconnaissance est occupé.";
            case SpeechRecognizer.ERROR_SERVER:
                return "Le service de reconnaissance a renvoyé une erreur.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "Aucune parole détectée.";
            default:
                return "Reconnaissance vocale indisponible.";
        }
    }
}
