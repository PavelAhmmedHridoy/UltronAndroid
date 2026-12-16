package com.ultron.app;

/** One to-do item. due == 0 means "no date". every > 0 makes it a LIVE task that repeats. */
final class Task {
    long id;
    String title = "";
    String notes = "";
    long due = 0;
    boolean remind = false;
    boolean done = false;
    long created = 0;
    String question = ""; // what Ultron must answer when the alarm rings
    String answer = "";
    // live task (repeats until stopped)
    long every = 0;       // seconds between runs, 0 = normal one-time task
    long untilAt = 0;     // stop at this time, 0 = until the user stops it
    String url = "";      // free public API or page that gives the live data
    String path = "";     // dotted path of the value inside a JSON answer, e.g. "price"
    String format = "";   // text to show, {v} is the value, e.g. "Bitcoin: ${v}"
    boolean ai = false;   // true = the AI thinks on every run (slow, at most every 30 s)
}
