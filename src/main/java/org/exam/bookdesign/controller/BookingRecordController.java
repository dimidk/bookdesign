package org.exam.bookdesign.controller;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.exam.bookdesign.config.KeycloakJwtAuthenticationConverter;
import org.exam.bookdesign.model.*;
import org.exam.bookdesign.repository.BookingRecordRepository;
import org.exam.bookdesign.repository.LabRepository;
import org.exam.bookdesign.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.swing.text.html.Option;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;


@RestController
@RequiredArgsConstructor
@Slf4j
@RequestMapping("/api")
public class BookingRecordController {

    private final BookingRecordRepository bookingRecordRepository;
    private final LabRepository labRepository;
    private final BookingRecordService bookingRecordService;
    private final BookingService bookingService;
    private final BookUserService bookUserService;
    private final SendEmailService sendEmailService;
    private final KeycloakJwtAuthenticationConverter keycloakJwtAuthenticationConverter;
    private final TicketingService ticketingService;
    private final ThreadService threadService;

    private String userRole;

    record BookingRecordRequest(
            @JsonProperty("id") int id,
            @JsonProperty("bookusername") String bookuser,
            @JsonProperty("labname") String labname,
            @JsonProperty("title") String title,
            @JsonProperty("start")
            //@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @JsonFormat(pattern="yyyy-MM-dd HH:mm", shape = JsonFormat.Shape.STRING) LocalDateTime start,
            @JsonProperty("end")
            //@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @JsonFormat(pattern="yyyy-MM-dd HH:mm", shape = JsonFormat.Shape.STRING) LocalDateTime end,
            @JsonProperty("labusername") String labuser
    ) {}
    record BookingRecordResponse(
            @JsonProperty("bookusername") String bookuser,
            @JsonProperty("labname") String labname,
            @JsonProperty("title") String title,
            @JsonProperty("start")
            //@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @JsonFormat(pattern="yyyy-MM-dd HH:mm:ss", shape = JsonFormat.Shape.STRING) LocalDateTime start,
            @JsonProperty("end")
            //@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @JsonFormat(pattern="yyyy-MM-dd HH:mm:ss", shape = JsonFormat.Shape.STRING) LocalDateTime end,
            @JsonProperty("labusername") String labuser
    ) {}

    record BookingRecordRespId(
            @JsonProperty("id") int id,
            @JsonProperty("bookusername") String bookuser,
            @JsonProperty("labname") String labname,
            @JsonProperty("title") String title,
            @JsonProperty("start")
            //@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @JsonFormat(pattern="yyyy-MM-dd HH:mm:ss", shape = JsonFormat.Shape.STRING) LocalDateTime start,
            @JsonProperty("end")
            //@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @JsonFormat(pattern="yyyy-MM-dd HH:mm:ss", shape = JsonFormat.Shape.STRING) LocalDateTime end,
            @JsonProperty("labusername") String labuser
    ) {}

    record TicketRequest(
            @JsonProperty("Content-Type") String contentType,
            @JsonProperty("K-Api-Key") String apiKey,
            @JsonProperty("projectAlias") String projectAlias,
            @JsonProperty("title") String title,
            @JsonProperty("description") String description,
            @JsonProperty("onBehalfOfUsername") String fromUser,
            @JsonProperty("descriptionIsHtml") boolean descrHtml

    ) {}

// Change 4: 9/12/2026 add public view of reservations

    @GetMapping(value="/public",produces = {"application/json"})
    public List<BookingRecordResponse>  getAll() {

        List<BookingRecord> bookingRecords = bookingRecordRepository.findAll();

        List<BookingRecordResponse> bookingRecordResponses = new ArrayList<>();

        for (BookingRecord bookingRecord : bookingRecords) {

            bookingRecordResponses.add(new BookingRecordResponse(
                    bookingRecord.getBookUser(),
                    bookingRecord.getLab(),
                    bookingRecord.getTitle(),
                    bookingRecord.getTimeslot().getStart(),
                    bookingRecord.getTimeslot().getEnd(),
                    bookingRecord.getLabUser().getLastname()

            ));
        }

        return bookingRecordResponses;

    }


   // @PreAuthorize("USER")
    @GetMapping(value = "/all",produces = {"application/json"})
    public String getAllBookingRecords() {

        List<BookingRecord> bookingRecords = bookingRecordRepository.findAll();


        List<Integer> sortById = bookingRecords.stream()
                .map(BookingRecord::getBookingRecordId).sorted().toList();

        return String.valueOf(sortById.get(sortById.size()-1));
    }


//    private String getUserRole(@AuthenticationPrincipal Jwt jwt) {
//
//        Map<String,Object> roles = jwt.getClaim("book-client");
//        Collection<Object> rolenames = roles.values();
//
//
//        return "role";
//    }

    @PostMapping(value = "/findBooking", produces = {"application/json"})
    public Optional<BookingRecordRespId> getBookingRecords(@RequestBody BookingRecordRequest bookingRecordReq) {

//        return bookingRecordRepository.getBookingRecordsByLab_Labname(labname);



        if (bookingRecordReq == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        log.info("record details {} {} {} {} {}",
                bookingRecordReq.bookuser, bookingRecordReq.labname, bookingRecordReq.start,
                bookingRecordReq.end, bookingRecordReq.labuser);

        List<BookingRecord> records = bookingService.filterBookingRecords(bookingRecordReq.labname, bookingRecordReq.start, 0);

        if (records.isEmpty()) {
            return Optional.empty();
        }
        if (records.size() > 1)
            log.info("there are many records, expecting one");

        return Optional.of(new BookingRecordRespId(
                records.get(0).getBookingRecordId(),
                records.get(0).getBookUser(),
                records.get(0).getLab(),
                records.get(0).getTitle(),
                records.get(0).getTimeslot().getStart(),
                records.get(0).getTimeslot().getEnd(),
                records.get(0).getLabUser().getFirstname()
        ));
    }

    @PostMapping(value="/newbooking", produces = {"application/json"})
    public Optional<BookingRecordRespId> newBooking(@RequestBody BookingRecordRequest bookingRecordReq,@AuthenticationPrincipal Jwt jwt)
            throws IOException {
    //public String newBooking(@RequestBody BookingRecord bookingRecord) {

        //if (bookingRecord == null) {
        if (bookingRecordReq == null) {
            log.info("bookingRecord is null");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        log.info("bookingRecordReq: {}", bookingRecordReq.toString());
        Lab lab = labRepository.getLabByLabname(bookingRecordReq.labname);
        log.info("Lab : {} {}", lab.getLab_id(),lab.getLabname());
        log.info("bookingRecordRequest start and end time: {} {} {}", bookingRecordReq.id,bookingRecordReq.start,bookingRecordReq.end);

//        log.info("displaying jwt token claims {}", getUserRole(jwt));

        log.info("getting user role {}", jwt.getClaimAsString("authorities"));

        BookingRecord bookingRecord = BookingRecord.builder()
                //.bookingRecordId(bookingRecordReq.id)
                .bookUser(bookingRecordReq.bookuser)
                .lab(bookingRecordReq.labname)
                .title(bookingRecordReq.title)
                .timeslot(ReservedSlot.builder()
                        .start(bookingRecordReq.start)
                        .end(bookingRecordReq.end)
                        .status(State.Reserved).build())
                .labUser(LabUser.builder()
                        .Firstname(bookingRecordReq.labuser)
                        .Lastname(bookingRecordReq.labuser)
                        .build())
                .build();

        log.info("bookingRecord created from request is {}", bookingRecord.toString());

        Optional<List<ReservedSlot>> result = bookingService.findBookRecordOverlap(bookingRecord,0);
        if (result.isPresent() && !result.get().isEmpty()) {
            log.info("Booking record cannot be added! There is overlap with the booking record");

            BookingRecordRespId res = null;
            return Optional.ofNullable(res);
        }

        bookingRecordService.add(bookingRecord);
        log.info("booking record added in db");

        Optional<BookUser> userOptional = bookUserService.findBookUserByUsername(bookingRecord.getBookUser());
        BookUser user = userOptional.get();
        // 25/11/26 correct datetime format and sending message
        String body = "Dear user " + user.getFullname() + ",\n\n";
        body = body + "Έγινε μια νέα κράτηση για εργαστήριο/αίθουσα " + bookingRecord.getLab() + " από " + bookingRecord.getTimeslot().getStart().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"));
        body = body + " μέχρι " + bookingRecord.getTimeslot().getEnd().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")) +"\n\n" ;

        HashMap<String,String> params = prepareEmailParams(bookingRecord.getBookUser(),bookingRecord,body);

//        ExecutorService emailExecutor = Executors.newSingleThreadExecutor();
//        emailExecutor.submit(new Runnable() {
//            @Override
//            public void run() {
//                sendEmailService.sendNewMail(params.get("To"), params.get("Subject"), "Έγινε μια νέα κράτηση για εργαστήριο/αίθουσα \n");
//                sendEmailService.sendNewMail("testdimi_1@mail.ntua.gr", params.get("Subject"), "Έγινε μια νέα κράτηση για εργαστήριο/αίθουσα \n");
//            }
//        });
//        emailExecutor.shutdown();


//check for booking-admin user the email if is correct
        threadService.myExecute(params,0);

        String username = jwt.getClaimAsString("preferred_username");
        //maybe a thread for ticketing is a better and faster approach. This goes for sending mail too
        createTicketingRequest(username,bookingRecord,0);

        return Optional.of(new BookingRecordRespId(
                bookingRecord.getBookingRecordId(),
                bookingRecordReq.bookuser,
                bookingRecordReq.labname,bookingRecordReq.title,bookingRecordReq.start,
                bookingRecordReq.end,bookingRecordReq.labuser));

    }

    @PostMapping(value="/repeat_booking/{start}/{end}")
    public Optional<Map<Integer,List<BookingRecordRespId>>> repeatNewBooking(@RequestBody BookingRecordRequest bookingRecordReq,
                                                            @PathVariable String start,
                                                            @PathVariable String end, @AuthenticationPrincipal Jwt jwt)
                                    throws IOException {

        Map<Integer,List<BookingRecordRespId>> resResp = new HashMap<>();

        //get time of repeated event
        String time = bookingRecordReq.start.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"));
        long weeks = bookingService.findWeeksToRepeat(start,end,time);

        List<BookingRecord> newRecords = new ArrayList<>();

        BookingRecord newRecord =  BookingRecord.builder()
                .bookUser(bookingRecordReq.bookuser)
                .lab(bookingRecordReq.labname)
                .title(bookingRecordReq.title)
                .labUser(LabUser.builder()
                .Firstname(bookingRecordReq.labuser)
                        .Lastname(bookingRecordReq.labuser)
                        .build())
                .timeslot(ReservedSlot.builder()
                        .start(bookingRecordReq.start)
                        .end(bookingRecordReq.end)
                        .status(State.Reserved)
                        .build())
                .build();

        Optional<List<ReservedSlot>> result = bookingService.findBookRecordOverlap(newRecord,weeks);
        List<BookingRecord> overlapRecords = bookingService.overlapedRecords(bookingRecordReq.labname,result.orElseThrow());
        log.info("overlap records {}",overlapRecords.stream().toList());

        List<BookingRecordRespId> bookingRecordRespIds = new ArrayList<>();
        if (!result.get().isEmpty()) {
            log.info("time slot is reserved already in db");
            bookingRecordRespIds = createResponseList(overlapRecords);
            resResp.put(0,bookingRecordRespIds);

            return Optional.of(resResp);
        }

        newRecords = bookingService.createNewRecords(newRecord,weeks);
        bookingRecordService.addAll(newRecords);

        log.info("booking record added in db");
        log.info("booking responses {}",bookingRecordRespIds.stream().toList());

        bookingRecordRespIds = createResponseList(newRecords);
        resResp.put(1,bookingRecordRespIds);

//        Optional<BookUser> userOptional = bookUserService.findBookUserByUsername(newRecord.getBookUser());
//        BookUser user = userOptional.get();
        String body = "Dear user " + newRecord.getBookUser() + ",\n\n";
//        body = body + "Κάνατε μια επαναλαμβανόμενη κράτηση για εργαστήριο/αίθουσα για " + weeks + 1 + " εβδομάδες\n";

    // 25/11/26 correct datetime format and sending message
        int repeatedTime = Integer.parseInt(Long.toString(weeks)) + 1;
        body = body + "Έγινε μια επαναλαμβανόμενη κράτηση για εργαστήριο/αίθουσα " + newRecord.getLab() + " από " + newRecord.getTimeslot().getStart().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"));
        body = body + " μέχρι " + newRecord.getTimeslot().getEnd().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")) + " για " + repeatedTime + " εβδομάδες\n";

        HashMap<String,String> params = prepareEmailParams(newRecord.getBookUser(),newRecord,body);

//        ExecutorService emailExecutor = Executors.newSingleThreadExecutor();
//        emailExecutor.submit(new Runnable() {
//            @Override
//            public void run() {
//                sendEmailService.sendNewMail(params.get("To"), params.get("Subject"), "Κάνατε μια επαναλαμβανόμενη κράτηση για εργαστήριο/αίθουσα για " + weeks+1 + " εβδομάδες");
//                sendEmailService.sendNewMail("testdimi_1@mail.ntua.gr", params.get("Subject"), "Έγινε επαναλαμβανόμενη κράτηση για εργαστήριο/αίθουσα για εβδομάδες "+weeks+1);
//            }
//        });
//        emailExecutor.shutdown();

        threadService.myExecute(params,weeks);

        String username = jwt.getClaimAsString("preferred_username");
        createTicketingRequest(username,newRecord,weeks);

        return Optional.of(resResp);
    }


    record DeleteBookingRequest(
                                @JsonProperty("id") int id,
                                @JsonProperty("bookusername") String bookuser,
                                @JsonProperty("labname") String labname,
                                @JsonProperty("title") String title,
                                @JsonProperty("start")
                                @JsonFormat(pattern="yyyy-MM-dd HH:mm", shape = JsonFormat.Shape.STRING)
                                LocalDateTime start,
                                @JsonProperty("end")
                                //@JsonFormat(pattern="yyyy-MM-dd HH:mm:ss", shape = JsonFormat.Shape.STRING)
                                @JsonFormat(pattern="yyyy-MM-dd HH:mm", shape = JsonFormat.Shape.STRING)
                                LocalDateTime end,
                                @JsonProperty("labusername") String labusername
                                ) {}

    @PostMapping(value = "/delete",produces = {"application/json"})
    public  DeleteBookingResponse deleteBookingRecord(@RequestBody DeleteBookingRequest deleteReq, @AuthenticationPrincipal Jwt jwt) {

        if (deleteReq == null) {
            log.info("bookingRecord is null");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        log.info("bookingRecordReq: {}", deleteReq.toString());

        Optional<BookingRecord> result = existDeleteRecordInLab(deleteReq.labname,deleteReq);
        if (result.isEmpty()) {
            log.info("bookingRecord is null");
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        BookingRecord bookingRecord = result.get();
        log.info("the booking record to delete {}",bookingRecord.getBookingRecordId());
        String username = jwt.getClaimAsString("preferred_username");

        List<GrantedAuthority> authorities = keycloakJwtAuthenticationConverter.convert(jwt).getAuthorities().stream()
                .filter(s -> s.getAuthority().contains("ADMIN")).toList();
        //.equals("USER")).toList();
        if (authorities.isEmpty()) {
            userRole = "USER";
        }
        else {
            userRole = authorities.get(0).getAuthority();
        }



        String role = jwt.getClaimAsString("authorities");
//        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
//        String username = auth.getName();

        log.info("username logged in: {} has role {}", username,role);
//        if (!username.equals(deleteReq.bookuser) && !role.contains("ROLE_ADMIN")) {
        if (!username.equals(deleteReq.bookuser) && !userRole.contains("ADMIN")) {
            log.info("Not authorized to delete record booked by {}",deleteReq.bookuser);
        }
        else if (bookingRecord.getBookingRecordId() != deleteReq.id){
            log.info("Try to delete other booking record");


        }
        else {
            bookingRecordService.deleteBookingRecord(bookingRecord);
            log.info("delete request {}", bookingRecord.toString());

            Optional<BookUser> userOptional = bookUserService.findBookUserByUsername(username);
            BookUser user = userOptional.get();
            String deleteBody = "Dear user " + user.getFullname() + ",\n\n";
            deleteBody = deleteBody + "Τα διατμηματικά εργαστήρια είναι ελεύθερα για κάποιες μέρες και ώρες μετά από ακυρώσεις.  \n";
            deleteBody = deleteBody + "Συγκεκριμένα το εργαστήριο " + bookingRecord.getLab() + " την ημερομηνία " + bookingRecord.getTimeslot().getStart().toLocalDate() +
                    " " + bookingRecord.getTimeslot().getStart().toString().split("T")[1] +" - "
                    + bookingRecord.getTimeslot().getEnd().toString().split("T")[1] + "\n";
            deleteBody = deleteBody + "Παρακαλώ ελέγξτε την περίπτωση αν επιθυμείτε να κάνετε κράτηση αυτές τις μέρες.  \n\n";
            deleteBody = deleteBody + "Με εκτίμηση \n\n" + "Central of National Technical University of Athens";

            HashMap<String,String> params = prepareEmailParams(username,bookingRecord,deleteBody);
//           sendEmail.emailParams(params);
            //too slow, thinking of using thread for sending mail and possibly using thread for creating ticket

            ExecutorService emailExecutorService = Executors.newSingleThreadExecutor();
            emailExecutorService.submit(new Runnable() {
                @Override
                public void run() {
                    try {
                            sendEmailService.sendNewMail(params.get("To"), params.get("Subject"),params.get("Body"));
//                            sendEmailService.sendNewMail(username, params.get("Subject"),params.get("Body"));
                            sendEmailService.sendNewMail("testdimi_1@mail.ntua.gr", params.get("Subject"),params.get("Body"));
                    }
                    catch (Exception e) {
                        log.error("error in email thread: ", e);
                    }

                }
            });
            emailExecutorService.shutdown();

//            threadService.myExecute(params,0);

//            sendEmailService.sendNewMail(params.get("To"), params.get("Subject"), params.get("Body"));
//            sendEmailService.sendNewMail("testdimi_1@mail.ntua.gr", params.get("Subject"), params.get("Body"));

        }
        
        return new DeleteBookingResponse(bookingRecord.getBookingRecordId(),
                bookingRecord.getBookUser(),
                bookingRecord.getTitle(),
                bookingRecord.getLab(),
                bookingRecord.getTimeslot().getStart(),
                bookingRecord.getTimeslot().getEnd(), bookingRecord.getLabUser().getFirstname());
    }

    //add JWT role to be sure for deletion rights

    @PostMapping(value="/repeat_deleting/{start}/{end}")
    public Optional<DeleteBookingResponse> repeatDeleteBooking(@RequestBody DeleteBookingRequest deleteReq,
                                                           @PathVariable String start,
                                                           @PathVariable String end)
    {

        if (deleteReq == null) {
            log.info("bookingRecord is null");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        log.info("bookingRecordReq: {}", deleteReq.toString());

        String time = deleteReq.start.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"));
        long weeks = bookingService.findWeeksToRepeat(start,end,time);

        Optional<BookingRecord> result = existDeleteRecordInLab(deleteReq.labname,deleteReq);
        if (result.isEmpty()) {
            log.info("bookingRecord is null");
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        BookingRecord bookingRecord = result.get();

        if (!bookingRecord.getBookUser().equals(deleteReq.bookuser)) {
            log.info("Not authorized to delete booking record");
        }
        else {
            List<BookingRecord> deletionRecords = bookingService.filterBookingRecords(deleteReq.labname, deleteReq.start, Integer.parseInt(String.valueOf(weeks)))
                    .stream().filter(rec -> rec.getTitle().equals(deleteReq.title)).collect(Collectors.toList());

//            deletionRecords.stream().forEach(deletionRecord -> {log.info("record to be deleted {}", deletionRecord.toString());});

            if (deletionRecords.isEmpty()) {
                log.info("There are no records to delete");
                return Optional.empty();
            }
            bookingService.deleteRepeatedBookings(deletionRecords);
            log.info("delete request {}", deleteReq.toString());

            String deleteBody = "Dear user " + bookingRecord.getBookUser() + ",\n\n";
            deleteBody = deleteBody + "Τα διατμηματικά εργαστήρια είναι ελεύθερα για κάποιες μέρες και ώρες μετά από ακυρώσεις.  \n";
            deleteBody = deleteBody + "Συγκεκριμένα το εργαστήριο " + bookingRecord.getLab() + " την ημερομηνία " + bookingRecord.getTimeslot().getStart().toLocalDate() +
                    " " + bookingRecord.getTimeslot().getStart().toString().split("T")[1] +"-"
                    + bookingRecord.getTimeslot().getEnd().toString().split("T")[1] + "\n";
            deleteBody = deleteBody + "Παρακαλώ ελέγξτε την περίπτωση αν επιθυμείτε να κάνετε κράτηση αυτές τις μέρες.  \n\n";
            deleteBody = deleteBody + "Με εκτίμηση \n\n" + "Central of National Technical University of Athens";

            HashMap<String,String> params = prepareEmailParams(bookingRecord.getBookUser(),bookingRecord,deleteBody);
//           sendEmail.emailParams(params);
            //too slow, thinking of using thread for sending mail and possibly using thread for creating ticket

            ExecutorService emailExecutorService = Executors.newSingleThreadExecutor();
            emailExecutorService.submit(new Runnable() {
                @Override
                public void run() {
                    try {
                        sendEmailService.sendNewMail(params.get("To"), params.get("Subject"),params.get("Body"));
//                        sendEmailService.sendNewMail(bookingRecord.getBookUser(), params.get("Subject"),params.get("Body"));
                        sendEmailService.sendNewMail("testdimi_1@mail.ntua.gr", params.get("Subject"),params.get("Body"));
                    }
                    catch (Exception e) {
                        log.error("error in email thread: ", e);
                    }

                }
            });
            emailExecutorService.shutdown();


        }

        return Optional.of(new DeleteBookingResponse(bookingRecord.getBookingRecordId(),
                bookingRecord.getBookUser(),
                bookingRecord.getTitle(),
                bookingRecord.getLab(),
                bookingRecord.getTimeslot().getStart(),
                bookingRecord.getTimeslot().getEnd(),
                bookingRecord.getLabUser().getFirstname()));

    }


    @PostMapping(value="/updateTitle/{id}")
    public ResponseEntity<HttpStatus> updateEvent(@RequestBody BookingRecordRequest bookingRecordReq, @PathVariable int id) {

        BookingRecord recordToUpdate = bookingRecordService.findBookingRecordById(id);

        BookingRecord recordUpdatedData = BookingRecord.builder()
                .bookingRecordId(bookingRecordReq.id)
                .bookUser(bookingRecordReq.bookuser)
                .lab(bookingRecordReq.labname)
                .labUser(LabUser.builder()
                        .Lastname(bookingRecordReq.labuser)
                        .Firstname(bookingRecordReq.labuser)
                        .build())
                .title(bookingRecordReq.title)
                .timeslot(ReservedSlot.builder()
                        .start(bookingRecordReq.start)
                        .end(bookingRecordReq.end)
                        .status(State.Reserved)
                        .build())
                .build();

        if (recordToUpdate.getTitle().equals(recordUpdatedData.getTitle())) {

            log.info("title is the same!");
            return new  ResponseEntity<>(HttpStatus.BAD_REQUEST);

        }

        bookingRecordService.update(recordUpdatedData);
        return ResponseEntity.ok(HttpStatus.OK);
    }

    @PostMapping(value="/updateDate/{id}")
    public ResponseEntity<HttpStatus> updateEventDate(@RequestBody BookingRecordRequest bookingRecordReq, @PathVariable int id) {

        BookingRecord recordToUpdate = bookingRecordService.findBookingRecordById(id);

        BookingRecord recordUpdatedData = BookingRecord.builder()
                .bookingRecordId(bookingRecordReq.id)
                .bookUser(bookingRecordReq.bookuser)
                .lab(bookingRecordReq.labname)
                .title(bookingRecordReq.title)
                .labUser(LabUser.builder()
                        .Lastname(bookingRecordReq.labuser)
                        .Firstname(bookingRecordReq.labuser)
                        .build())
                .timeslot(ReservedSlot.builder()
                        .start(bookingRecordReq.start)
                        .end(bookingRecordReq.end)
                        .status(State.Reserved)
                        .build())
                .build();

        Optional<List<ReservedSlot>> result = bookingService.findBookRecordOverlap(recordUpdatedData,0);
        if (!result.get().isEmpty()) {

            log.info("Booking record update can't be done because of overlap");
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }

        bookingRecordService.update(recordUpdatedData);
        return new ResponseEntity<>(HttpStatus.OK);

    }

    @PostMapping(value="/updateTime/{id}")
    public ResponseEntity<HttpStatus> updateTimeSlot(@RequestBody BookingRecordRequest bookingRecordReq, @PathVariable int id) {

        if (id <= -1 || bookingRecordReq == null) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }


        BookingRecord recordToUpdate = bookingRecordService.findBookingRecordById(id);

        if (recordToUpdate.getBookingRecordId() != bookingRecordReq.id) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }

        recordToUpdate.getTimeslot().setEnd(bookingRecordReq.end);
        bookingRecordService.update(recordToUpdate);

        return new ResponseEntity<>(HttpStatus.OK);
    }


    private List<BookingRecordRespId> createResponseList(List<BookingRecord> records) {

        List<BookingRecordRespId> bookingRecordRespIds = new ArrayList<>();
        records.forEach(record -> {
            bookingRecordRespIds.add(new BookingRecordRespId(
                    record.getBookingRecordId(),
                    record.getBookUser(),
                    record.getLab(),
                    record.getTitle(),
                    record.getTimeslot().getStart(),
                    record.getTimeslot().getEnd(),
                    record.getLabUser().getFirstname()
            ));
        });
        return bookingRecordRespIds;
    }

    private Optional<BookingRecord> existDeleteRecordInLab(String labname,DeleteBookingRequest deleteReq) {

        List<BookingRecord> records = bookingRecordService.findBookingRecordsByLabname(labname);
        Optional<BookingRecord> resultById = records.stream().filter(r -> r.getBookingRecordId() == deleteReq.id).findFirst();

        Optional<BookingRecord> result = records.stream().filter(r ->
                (r.getTimeslot().getStart().equals(deleteReq.start)
                        && r.getTimeslot().getEnd().equals(deleteReq.end))).findFirst();
        if (result.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        if (resultById.isPresent()) {
            log.info("Delete record id is {}", deleteReq.id);
            log.info("Delete record details in string {}", deleteReq.toString());
        }

        BookingRecord bookingRecord = result.get();
        if (!records.contains(bookingRecord)) {
            return Optional.empty();
        }

        return Optional.of(bookingRecord);
    }

    private HashMap<String,String> prepareEmailParams(String username, BookingRecord record, String body) {

        HashMap<String,String> params = new HashMap<>();

        Optional<BookUser> userOptional = bookUserService.findBookUserByUsername(username);
        BookUser user = userOptional.get();
        String timeStart = record.getTimeslot().getStart().toString().split("T")[1];
        String timeEnd = record.getTimeslot().getEnd().toString().split("T")[1];
        String dateStart = record.getTimeslot().getStart().toString().split("T")[0];

//        String to  = user.getEmail();
//        String to = "dimideka.dimi@gmail.com";
        String to = user.getEmail();
        params.put("To",to);

        String subject = "Κρατήσεις Εργαστηρίων / Αιθουσών!";
        params.put("Subject",subject);

//        String body = "Dear user " + user.getFullname() + ",\n\n";
//        body = body + "Τα διατμηματικά εργαστήρια είναι ελεύθερα για κάποιες μέρες και ώρες μετά από ακυρώσεις.  \n";
//        body = body + "Συγκεκριμένα το εργαστήριο " + record.getLab() + " την ημερομηνία " + dateStart + " " + timeStart +"-" + timeEnd + "\n";
//        body = body + "Παρακαλώ ελέγξτε την περίπτωση αν επιθυμείτε να κάνετε κράτηση αυτές τις μέρες.  \n\n";
//        body = body + "Με εκτίμηση \n\n" + "Central of National Technical University of Athens";

        params.put("Body",body);
        return params;
    }

    private void createTicketingRequest(String username, BookingRecord bookingRecord, long weeks) throws IOException {

        String description = "";

        // 25/11/26 correct datetime format and sending message

        if (weeks == 0)
            description = "Έγινε νέα κράτηση για το  " + bookingRecord.getLab() + " από  " + bookingRecord.getTimeslot().getStart().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")) +
                    " μέχρι " + bookingRecord.getTimeslot().getEnd().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"));
        else {
            weeks++;
            description = "Έγινε επαναλαμβανόμενη κράτηση για το  " + bookingRecord.getLab() + " από  " + bookingRecord.getTimeslot().getStart().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")) +
                    " μέχρι " + bookingRecord.getTimeslot().getEnd().format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")) + " για " + weeks + " εβδομάδες";
        }

        Ticket ticket = Ticket.builder()
//                .projectAlias("test")
                .projectAlias("lbook")
                .title("Νέα Κράτηση " + bookingRecord.getTitle())
                .description(description)
                .onBehalfOfUsername(username.split("@")[0])
                .descriptionIsHtml(false)
                .build();
        if (bookingRecord.getBookUser().contains("admin"))
            ticket.setOnBehalfOfUsername("dekadimi");

        try {
            ticketingService.sendTicket(ticket);
        } catch (org.apache.hc.core5.http.ParseException e) {
            log.error("Failed to send ticket", e);
        }

    }

}
