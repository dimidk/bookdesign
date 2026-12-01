package org.exam.bookdesign.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ThreadService extends Thread {


    private final SendEmailService sendEmailService;

    public void myExecute(HashMap<String,String> params, long weeks) {

        ExecutorService executorService = Executors.newSingleThreadExecutor();
        int repeatedTime;

        if (weeks == 0) {
            repeatedTime = 0;
        } else {
            repeatedTime = Integer.parseInt(Long.toString(weeks)) + 2;
        }

        executorService.submit(new Runnable() {
            @Override
            public void run() {
                sendEmailService.sendNewMail(params.get("To"), params.get("Subject"), params.get("Body"));
                sendEmailService.sendNewMail("testdimi_1@mail.ntua.gr", params.get("Subject"), params.get("Body"));
            }
        });

        executorService.shutdown();
    }




}
