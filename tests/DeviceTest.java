package com.dsh.screenfilter;
public class DeviceTest {
    public static void main(String[] args) {
        String report=new SelfTest().run();
        System.out.println(report);
        if(report.contains("失败"))System.exit(1);
    }
}
