package com.sansi.app.privilege;

interface IPrivilegedService {
    void destroy() = 16777114;
    boolean grantSelfPermissions(String packageName) = 1;
    boolean forceStopPackage(String packageName) = 2;
    boolean pressHome() = 3;
    String getTopTaskPackage() = 4;
}
