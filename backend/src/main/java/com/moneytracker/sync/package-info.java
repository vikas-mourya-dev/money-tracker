/**
 * Offline sync for the Android app: push local changes with the version last seen, pull everything changed since a
 * cursor, and a one-time import of the data a guest made before signing in. Money is in minor units (paise) and
 * times are epoch milliseconds, UTC.
 */
package com.moneytracker.sync;
