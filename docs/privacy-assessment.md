# First privacy assessment

> **Draft, not legal advice.** Written by the developer on 24 December 2026, before any personal data is processed. A lawyer must review it, and it must be completed for the real client before the first pilot. See the [pilot gate](adr/0012-pilot-gate.md).

## What we plan to do

Take photos of a vehicle at pickup and return, find new damage, and let a person decide whether the renter pays. Later, software marks and compares the damage.

**Why this needs an assessment:** the result can cost a person money, photos may show faces and places, and software helps to make the decision.

| Role | Who |
| --- | --- |
| Controller for inspections and claims | The client, such as a rental company |
| Processor for inspections and claims | Us |
| Controller for training photos | To be confirmed by the lawyer. Probably us, or both |
| People concerned | Renters, passers-by in photos, client staff |

## Personal data

Retention periods are proposals. "Closed" means that the rental is finished and no claim is open.

| Data | Purpose | Kept until | Responsible |
| --- | --- | --- | --- |
| Original photos, which may show plates, faces and places | Evidence of the vehicle's condition | 12 months after closed | Client |
| Blurred copies | Showing photos on screens and in reports | Same as the original | Client |
| Plate, VIN and vehicle details | Finding the right vehicle | 12 months after closed | Client |
| Booking reference, times, odometer, fuel | Linking photos to a rental | 12 months after closed | Client |
| Renter's name and signature | Showing who confirmed what | 12 months after closed | Client |
| Renter's contact for notices | Telling them about a claim | Claim closed, plus 30 days | Client |
| Findings, claims, prices, dispute text | Deciding and explaining a charge | 12 months after closed | Client |
| Phone model and location | Checking evidence. **Off by default** | Same as the photo | Client |
| Staff name, email, role, login events | Access and accountability | Account closed, plus 12 months | Client, with us |
| Audit log, with identifiers and no names | Proving who did what | To be decided, longer than the data it covers | Client, with us |
| Technical logs and traces, without personal data | Running the service | 30 days | Us |
| Training photos, with separate permission | Improving the models | Date in the signed form | To be confirmed |

A legal hold stops deletion while a dispute or court case is open.

**We do not collect:** identity documents, payment details, date of birth, or anything used to recognise a face.

## Is it necessary?

| Question | Answer |
| --- | --- |
| Could we use less data? | Yes, and we do: no location by default, no interior photos, no identity documents |
| Could we blur before storing? | Not the original, because changing it weakens the evidence. It stays locked, and people see the blurred copy |
| Is software needed for the decision? | No. It suggests, and a person decides every charge |
| Can a renter refuse? | The client must offer another way, such as a paper inspection. To be agreed in each contract |

## Risks to people

Likelihood and harm are first estimates, after the listed measures.

| Risk | Measures | Phase | Likelihood | Harm |
| --- | --- | --- | --- | --- |
| Charged for damage they did not cause | Same-spot check, named human approval, equal view of the evidence, dispute with another reviewer | 3, 5 | Medium | High |
| The reviewer trusts the software blindly | Confidence shown, never "certain"; speed and overturn rate tracked | 3 | Medium | High |
| Software works worse for some cars, colours or light | Scores per group, no release if one gets worse | 4 | Medium | Medium |
| Another company sees their data | Row-level security, isolation tests | 1 | Low | High |
| Photos show bystanders or a home | Capture guidance, blurring, no location by default | 2, 3 | High | Low |
| Blurring misses a face or plate | Failed blurring holds the photo back; spot checks | 3 | Medium | Medium |
| Data is kept too long | Automatic deletion, set per client | 3 | Low | Medium |
| Data is stolen | Encryption, short links, second factor, penetration test | 1 to 6 | Low | High |
| Photos are used for training without agreement | Off by default, separate form and storage | 4 | Low | Medium |
| A model reveals or cannot forget a photo | Explained in the form, deleted photos left out of later models | 4 | Low | Low |

**Highest remaining risk:** a wrong charge that a tired reviewer approves. The pilot must measure this before any wider use.

## People's rights

| Right | How it will work | Phase |
| --- | --- | --- |
| To be told | Notice before the first photo, in a language they read | 2 |
| To see their data | The renter sees the same evidence as the reviewer; export on request | 3 |
| To correct it | A new linked version, because sealed records never change | 2 |
| To have it deleted | The retention job deletes it, unless a legal hold applies | 3 |
| To object to a decision | Dispute, answered by another person with a written reason | 3 |

Requests go to the client, who is the controller. We must help within a time agreed in the contract.

## The law, as far as we know

- **Sri Lanka:** core duties of the Personal Data Protection Act [start on 1 January 2027](https://www.ft.lk/front-page/Data-protection-compliance-regime-takes-effect-on-1-Jan-2027/44-795776). Personal rights and penalties [had no start date](https://www.themorning.lk/articles/PhpuUcbXhyWGjLWrhoGD) as of 16 November 2026. We build for them anyway.
- **Other countries:** not assessed. Each new country needs its own check before a client there starts.

## Questions for the lawyer

1. On what legal basis may a client photograph the vehicle and process the renter's data? Is consent needed, or is the contract enough?
2. Who is the controller for training, and is a client's agreement enough for photos of its renters?
3. Does software that suggests damage count as an automated decision when a person approves every charge? And when it closes a clean return by itself?
4. How long may, or must, evidence for a charge be kept?
5. When may a legal hold override a request for deletion?
6. What must we do if data is stored outside Sri Lanka?
7. How quickly must a breach be reported, to whom, and by whom?
8. Do we need a data protection officer, or must we register with the Authority?
9. How strong is a typed name with a confirmation tick as a signature?
10. May a charge stand if the renter never replies?

## Before the first pilot

- [ ] Lawyer's answers recorded here
- [ ] Client, storage country and real retention periods filled in
- [ ] Privacy notice and client contract approved
- [ ] Measures for phases 1 to 3 built and tested
- [ ] Remaining risks accepted in writing by the client and the owner
