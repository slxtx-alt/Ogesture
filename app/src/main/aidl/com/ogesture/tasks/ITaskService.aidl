package com.ogesture.tasks;

/** Runs in Shizuku's process, which may use the system's recent-apps list. */
interface ITaskService {
    /** The task in front (-1 for the home screen), then every recent task, newest first. */
    int[] recentTasks() = 1;

    boolean open(int taskId, boolean older) = 2;

    /** Transaction code reserved by Shizuku for shutting the service down. */
    void destroy() = 16777114;
}
