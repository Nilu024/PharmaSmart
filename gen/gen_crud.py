import os
J='/home/claude/pharmasmart/src/main/java/com/pharmasmart/'
T='/home/claude/pharmasmart/src/main/resources/templates/'
def cap(s): return s[0].upper()+s[1:]
# field: (name, label, kind[text|email|textarea], required, max, pattern)
M=[
 dict(e='Category',path='categories',title='Categories',singular='category',icon='bi-tags',nameField='categoryName',status=True,
  fields=[('categoryName','Category name','text',True,100,None),('description','Description','text',False,255,None)],
  cols=[('Name','categoryName'),('Description','description')],roles="'ADMIN','INVENTORY_MANAGER'"),
 dict(e='Manufacturer',path='manufacturers',title='Manufacturers',singular='manufacturer',icon='bi-buildings',nameField='manufacturerName',status=False,
  fields=[('manufacturerName','Manufacturer name','text',True,150,None),('contactNumber','Contact number','text',False,20,'^$|^[0-9+\\\\- ]{7,20}$'),('email','Email','email',False,150,None),('address','Address','textarea',False,2000,None)],
  cols=[('Name','manufacturerName'),('Contact','contactNumber'),('Email','email')],roles="'ADMIN','INVENTORY_MANAGER'"),
 dict(e='ActiveIngredient',path='ingredients',title='Active ingredients',singular='ingredient',icon='bi-droplet-half',nameField='ingredientName',status=False,
  fields=[('ingredientName','Ingredient name','text',True,150,None),('standardName','Standardised name (used for generic matching)','text',False,150,None),('description','Description','textarea',False,2000,None)],
  cols=[('Name','ingredientName'),('Standard name','standardName')],roles="'ADMIN','INVENTORY_MANAGER'"),
 dict(e='Supplier',path='suppliers',title='Suppliers',singular='supplier',icon='bi-truck',nameField='supplierName',status=True,
  fields=[('supplierName','Supplier name','text',True,150,None),('contactPerson','Contact person','text',False,100,None),('phone','Phone','text',False,20,'^$|^[0-9+\\\\- ]{7,20}$'),('email','Email','email',False,150,None),('gstNumber','GSTIN','text',False,30,'^$|^[0-9A-Za-z]{15}$'),('address','Address','textarea',False,2000,None)],
  cols=[('Name','supplierName'),('Contact','contactPerson'),('Phone','phone'),('GSTIN','gstNumber')],roles="'ADMIN','INVENTORY_MANAGER'"),
 dict(e='Customer',path='customers',title='Customers',singular='customer',icon='bi-people',nameField='customerName',status=False,
  fields=[('customerName','Customer name','text',True,150,None),('phone','Phone','text',False,20,'^$|^[0-9+\\\\- ]{7,20}$'),('email','Email','email',False,150,None),('stateCode','GST state code (2 digits, e.g. 27)','text',False,2,'^$|^[0-9]{2}$'),('gstin','GSTIN (for B2B invoices)','text',False,15,'^$|^[0-9A-Za-z]{15}$'),('address','Address','textarea',False,2000,None)],
  cols=[('Name','customerName'),('Phone','phone'),('Email','email')],roles="'ADMIN','PHARMACIST','CASHIER'"),
]
for m in M:
    e=m['e']; var=e[0].lower()+e[1:]; path=m['path']; fields=m['fields']
    # ---- form DTO
    d=['package com.pharmasmart.dto;','','import jakarta.validation.constraints.*;','','public class %sForm {'%e,'    private Long id;','']
    for n,l,k,req,mx,pat in fields:
        if req: d.append('    @NotBlank(message = "%s is required")'%l.split(' (')[0])
        d.append('    @Size(max = %d, message = "Must be at most %d characters")'%(mx,mx))
        if k=='email': d.append('    @Email(message = "Enter a valid email address")')
        if pat: d.append('    @Pattern(regexp = "%s", message = "Invalid format")'%pat)
        d.append('    private String %s;'%n); d.append('')
    d.append('    public Long getId() { return id; }\n    public void setId(Long id) { this.id = id; }')
    for n,*_ in fields: d.append('    public String get%s() { return %s; }\n    public void set%s(String %s) { this.%s = %s; }'%(cap(n),n,cap(n),n,n,n))
    d.append('}'); open(J+'dto/%sForm.java'%e,'w').write('\n'.join(d)+'\n')
    # ---- service
    sets='\n'.join('        x.set%s(Strings.blankToNull(f.get%s()));'%(cap(n),cap(n)) if not req else '        x.set%s(f.get%s().trim());'%(cap(n),cap(n)) for n,l,k,req,mx,pat in fields)
    frm='\n'.join('        f.set%s(x.get%s());'%(cap(n),cap(n)) for n,*_ in fields)
    snap=', '.join('"%s", String.valueOf(x.get%s())'%(n,cap(n)) for n,*_ in fields[:5])
    toggle=''
    if m['status']:
        toggle='''
    @Transactional
    public void toggleStatus(Long id) {
        %(e)s x = get(id);
        String old = x.getStatus();
        x.setStatus(Statuses.ACTIVE.equals(old) ? Statuses.INACTIVE : Statuses.ACTIVE);
        audit.log("%(U)s_STATUS_CHANGED", "%(e)s", x.getId(), Map.of("status", old), Map.of("status", x.getStatus()));
    }
'''%dict(e=e,U=e.upper())
    else:
        toggle='''
    @Transactional
    public void delete(Long id) {
        %(e)s x = get(id);
        Map<String, Object> before = snapshot(x);
        try {
            repo.delete(x);
            repo.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("This %(s)s is referenced by other records and cannot be deleted.");
        }
        audit.log("%(U)s_DELETED", "%(e)s", id, before, null);
    }
'''%dict(e=e,U=e.upper(),s=m['singular'])
    imp_status='import com.pharmasmart.constants.Statuses;\n' 
    svc='''package com.pharmasmart.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.%(e)sForm;
import com.pharmasmart.entity.%(e)s;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.%(e)sRepository;
import com.pharmasmart.util.Strings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class %(e)sService {
    private final %(e)sRepository repo;
    private final AuditService audit;

    public %(e)sService(%(e)sRepository repo, AuditService audit) { this.repo = repo; this.audit = audit; }

    @Transactional(readOnly = true)
    public Page<%(e)s> search(String q, int page) {
        return repo.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("%(nf)s")));
    }

    @Transactional(readOnly = true)
    public %(e)s get(Long id) {
        return repo.findById(id).orElseThrow(() -> new ResourceNotFoundException("%(e)s %%d not found".formatted(id)));
    }

    @Transactional(readOnly = true)
    public %(e)sForm toForm(Long id) {
        %(e)s x = get(id);
        %(e)sForm f = new %(e)sForm();
        f.setId(x.getId());
%(frm)s
        return f;
    }

    @Transactional
    public %(e)s save(%(e)sForm f) {
        boolean create = f.getId() == null;
        %(e)s x = create ? new %(e)s() : get(f.getId());
        Map<String, Object> before = create ? null : snapshot(x);
%(sets)s
%(newstatus)s
        x = repo.save(x);
        audit.log(create ? "%(U)s_CREATED" : "%(U)s_UPDATED", "%(e)s", x.getId(), before, snapshot(x));
        return x;
    }
%(toggle)s
    private static Map<String, Object> snapshot(%(e)s x) {
        Map<String, Object> m = new LinkedHashMap<>();
%(snapfill)s
        return m;
    }
}
'''%dict(e=e,nf=m['nameField'],frm=frm,sets=sets,U=e.upper(),toggle=toggle,
        newstatus='        if (create) { x.setStatus(Statuses.ACTIVE); }' if m['status'] else '',
        snapfill='\n'.join('        m.put("%s", x.get%s());'%(n,cap(n)) for n,*_ in fields))
    open(J+'service/%sService.java'%e,'w').write(svc)
    # ---- controller
    tg=('''
    @PostMapping("/{id}/toggle")
    @PreAuthorize("hasAnyRole(%(r)s)")
    public String toggle(@PathVariable Long id, RedirectAttributes ra) {
        service.toggleStatus(id);
        ra.addFlashAttribute("successMessage", "Status updated.");
        return "redirect:/%(p)s";
    }
''' if m['status'] else '''
    @PostMapping("/{id}/delete")
    @PreAuthorize("hasAnyRole(%(r)s)")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            service.delete(id);
            ra.addFlashAttribute("successMessage", "%(S)s deleted.");
        } catch (BusinessRuleException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/%(p)s";
    }
''')%dict(r=m['roles'],p=path,S=cap(m['singular']))
    ctl='''package com.pharmasmart.controller;

import com.pharmasmart.dto.%(e)sForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.%(e)sService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/%(p)s")
public class %(e)sController {
    private final %(e)sService service;

    public %(e)sController(%(e)sService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page));
        model.addAttribute("q", q);
        return "%(p)s/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole(%(r)s)")
    public String create(Model model) {
        model.addAttribute("form", new %(e)sForm());
        return "%(p)s/form";
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasAnyRole(%(r)s)")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("form", service.toForm(id));
        return "%(p)s/form";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole(%(r)s)")
    public String save(@Valid @ModelAttribute("form") %(e)sForm form, BindingResult result, RedirectAttributes ra) {
        if (result.hasErrors()) { return "%(p)s/form"; }
        service.save(form);
        ra.addFlashAttribute("successMessage", "%(S)s saved.");
        return "redirect:/%(p)s";
    }
%(tg)s}
'''%dict(e=e,p=path,r=m['roles'],S=cap(m['singular']),tg=tg)
    open(J+'controller/%sController.java'%e,'w').write(ctl)
    # ---- templates
    th=''.join('<th scope="col">%s</th>'%l for l,_ in m['cols'])
    tds=''.join('<td th:text="${row.%s}">-</td>'%f for _,f in m['cols'])
    if m['status']:
        th+='<th scope="col">Status</th>'; tds+='<td><span th:replace="~{fragments/components :: statusBadge(${row.status})}"></span></td>'
        act='''<form th:action="@{/%(p)s/{id}/toggle(id=${row.id})}" method="post" class="d-inline" th:if="${roles.contains('ADMIN') or roles.contains('INVENTORY_MANAGER')}"
                      th:attr="data-confirm=${row.status == 'ACTIVE'} ? 'Deactivate this %(s)s?' : 'Reactivate this %(s)s?'">
                    <button class="btn btn-sm btn-outline-secondary" th:text="${row.status == 'ACTIVE'} ? 'Deactivate' : 'Activate'">Toggle</button></form>'''
    else:
        act='''<form th:action="@{/%(p)s/{id}/delete(id=${row.id})}" method="post" class="d-inline" data-confirm="Delete this %(s)s? This cannot be undone." th:if="${roles.contains('ADMIN') or roles.contains('INVENTORY_MANAGER')}">
                    <button class="btn btn-sm btn-outline-danger">Delete</button></form>'''
    act=act%dict(p=path,s=m['singular'])
    wr=m['roles']
    canw="${roles.contains('ADMIN') or roles.contains('INVENTORY_MANAGER')}" if 'INVENTORY' in wr else "${roles.contains('ADMIN') or roles.contains('PHARMACIST') or roles.contains('CASHIER')}"
    lst='''<!DOCTYPE html>
<html lang="en" xmlns:th="http://www.thymeleaf.org"
      th:replace="~{fragments/layout :: page(title='%(t)s', active='%(p)s', content=~{::main})}">
<head><title>%(t)s</title></head>
<body>
<main>
    <div class="ps-panel">
        <div class="ps-panel-head">
            <form th:action="@{/%(p)s}" method="get" class="d-flex gap-2">
                <input class="form-control form-control-sm" type="search" name="q" th:value="${q}" placeholder="Search %(tl)s" aria-label="Search">
                <button class="btn btn-sm btn-outline-primary" type="submit">Search</button>
            </form>
            <a class="btn btn-sm btn-primary" th:href="@{/%(p)s/new}" th:if="%(canw)s"><i class="bi bi-plus-lg"></i> Add %(s)s</a>
        </div>
        <div class="table-responsive" th:if="${!page.content.isEmpty()}">
            <table class="table ps-table align-middle mb-0">
                <thead><tr>%(th)s<th scope="col" class="text-end">Actions</th></tr></thead>
                <tbody>
                <tr th:each="row : ${page.content}">%(tds)s
                    <td class="text-end text-nowrap">
                        <a class="btn btn-sm btn-outline-primary" th:href="@{/%(p)s/{id}/edit(id=${row.id})}" th:if="%(canw)s">Edit</a>
                        %(act)s
                    </td>
                </tr>
                </tbody>
            </table>
        </div>
        <th:block th:if="${page.content.isEmpty()}"><div th:replace="~{fragments/components :: emptyState('%(icon)s', 'No %(tl)s found', 'Add a %(s)s or change the search.')}"></div></th:block>
        <div class="mt-3"><nav th:replace="~{fragments/components :: pagination(${page}, '/%(p)s', ${q})}"></nav></div>
    </div>
</main>
</body>
</html>
'''%dict(t=m['title'],p=path,tl=m['title'].lower(),s=m['singular'],th=th,tds=tds,act=act,icon=m['icon'],canw=canw)
    open(T+path+'/list.html','w').write(lst)
    flds='\n'.join('            <div th:replace="~{fragments/forms :: %s(\'%s\', \'%s\'%s)}"></div>'%('area' if k=='textarea' else 'field',n,l,'' if k=='textarea' else ", '%s'"%('email' if k=='email' else 'text')) for n,l,k,r,mx,p in fields)
    frm_t='''<!DOCTYPE html>
<html lang="en" xmlns:th="http://www.thymeleaf.org"
      th:replace="~{fragments/layout :: page(title='%(t)s', active='%(p)s', content=~{::main})}">
<head><title>%(t)s</title></head>
<body>
<main>
    <div class="ps-panel" style="max-width: 44rem;">
        <h2 class="fs-5 mb-3" th:text="${form.id == null} ? 'New %(s)s' : 'Edit %(s)s'">Form</h2>
        <form th:action="@{/%(p)s}" th:object="${form}" method="post" novalidate>
            <input type="hidden" th:field="*{id}">
%(flds)s
            <div class="d-flex gap-2">
                <button type="submit" class="btn btn-primary">Save</button>
                <a class="btn btn-outline-secondary" th:href="@{/%(p)s}">Cancel</a>
            </div>
        </form>
    </div>
</main>
</body>
</html>
'''%dict(t=m['title'],p=path,s=m['singular'],flds=flds)
    open(T+path+'/form.html','w').write(frm_t)
print('generated',len(M),'crud modules')
